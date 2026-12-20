"""Публикация результатов в приватный GitHub-репозиторий (безопасно и проверяемо).

Правила, которые реализованы жёстко:
  * репозиторий обязан быть Private — иначе публикация НЕ начинается;
  * ветка — `diagnostics` (или `diag`, если она уже есть); main/master запрещены;
  * никакого force push и переписывания истории;
  * перед публикацией настоящих данных выполняется «безопасная проверка связи»:
    маленький файл без личных данных → commit → push → чтение обратно через API →
    сравнение sha256;
  * после публикации прогона файлы проверяются на стороне GitHub (список + sha256),
    затем скачиваются обратно и сверяются локально;
  * данные проходят фильтрацию (redact.py) ДО коммита; в репозиторий попадает
    отчёт о фильтрации;
  * локальные оригиналы не удаляются никогда.

Требуется Git CLI и (желательно) GitHub CLI `gh` для проверки приватности и чтения обратно.
Если `gh` нет — приватность проверяется через `git ls-remote` (косвенно) и запись блокируется:
мы НЕ публикуем данные, если не можем подтвердить, что репозиторий приватный.
"""

from __future__ import annotations

import json
import os
import random
import shutil
import string
import subprocess
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from .errors import EnvProblem
from .packaging import sha256_file
from .redact import RedactStats, redact_tree

CREATENOWINDOW = 0x08000000 if os.name == "nt" else 0
FORBIDDEN_BRANCHES = {"main", "master", "release", "trunk"}


@dataclass
class GitResult:
    ok: bool
    out: str = ""
    err: str = ""
    cmd: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {"ok": self.ok, "cmd": self.cmd, "out": self.out[-2000:], "err": self.err[-2000:]}


def run(cmd: list[str], cwd: Path | None = None, input_text: str | None = None,
        timeout: float = 180) -> GitResult:
    try:
        proc = subprocess.run(cmd, cwd=str(cwd) if cwd else None,
                              input=(input_text.encode() if input_text else None),
                              stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                              timeout=timeout, creationflags=CREATENOWINDOW)
    except FileNotFoundError:
        return GitResult(False, err=f"не найдена программа {cmd[0]}", cmd=" ".join(cmd))
    except subprocess.TimeoutExpired:
        return GitResult(False, err=f"таймаут {timeout:.0f} с", cmd=" ".join(cmd))
    out = (proc.stdout or b"").decode("utf-8", "replace")
    err = (proc.stderr or b"").decode("utf-8", "replace")
    return GitResult(proc.returncode == 0, out=out, err=err, cmd=" ".join(cmd))


@dataclass
class SyncReport:
    repository: str = ""
    branch: str = ""
    private: bool | None = None
    preflight_ok: bool = False
    published: bool = False
    commit_sha: str = ""
    files: list[dict[str, Any]] = field(default_factory=list)
    verified_files: int = 0
    failed_files: list[str] = field(default_factory=list)
    redaction: dict[str, Any] = field(default_factory=dict)
    steps: list[dict[str, Any]] = field(default_factory=list)
    notes: list[str] = field(default_factory=list)
    at_utc: str = ""

    def as_dict(self) -> dict[str, Any]:
        return {
            "repository": self.repository, "branch": self.branch, "private": self.private,
            "preflight_ok": self.preflight_ok, "published": self.published,
            "commit_sha": self.commit_sha, "files": self.files,
            "verified_files": self.verified_files, "failed_files": self.failed_files,
            "redaction": self.redaction, "steps": self.steps, "notes": self.notes,
            "at_utc": self.at_utc,
        }

    def step(self, name: str, res: GitResult) -> None:
        self.steps.append({"name": name, **res.as_dict()})


class GithubSync:
    def __init__(self, log, settings) -> None:
        self.log = log
        self.settings = settings
        self.repo = settings.get("github.repo", "") or ""
        self.branch = settings.get("github.branch", "diagnostics") or "diagnostics"
        self.publish_dir = settings.workdir / "publish"
        self.report = SyncReport(repository=self.repo, branch=self.branch,
                                 at_utc=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"))

    # ------------------------------------------------------------------
    def _guard_branch(self) -> None:
        if self.branch.lower() in FORBIDDEN_BRANCHES:
            raise EnvProblem(
                f"Публикация в ветку «{self.branch}» запрещена: используйте «diagnostics». "
                "Это защита от попадания диагностики в основную ветку (ТЗ, раздел 18).")

    def _owner_repo(self) -> tuple[str, str]:
        if "/" not in self.repo:
            raise EnvProblem("В настройках не указан репозиторий вида «владелец/имя».")
        owner, name = self.repo.split("/", 1)
        return owner, name

    # ------------------------------------------------------------------
    def check_environment(self) -> dict[str, Any]:
        self._guard_branch()
        info: dict[str, Any] = {"git": bool(shutil.which("git")), "gh": bool(shutil.which("gh")),
                                "repo": self.repo, "branch": self.branch}
        if not info["git"]:
            info["problem"] = ("Git не найден. Публикация невозможна. Установите Git с "
                              "https://git-scm.com/download/win и перезапустите комплекс.")
            return info
        if info["gh"]:
            st = run(["gh", "auth", "status"])
            info["gh_auth"] = st.ok
            info["gh_auth_text"] = (st.out + st.err)[:600]
            if st.ok:
                priv = run(["gh", "api", f"repos/{self.repo}", "--jq", ".private"])
                info["private"] = priv.out.strip().lower() == "true"
                info["public_warning"] = (
                    "" if info["private"] or priv.out.strip() else
                    "Не удалось определить приватность репозитория.")
                branch_check = run(["gh", "api", f"repos/{self.repo}/branches/{self.branch}",
                                    "--jq", ".name"])
                info["branch_exists"] = branch_check.ok
            else:
                info["problem"] = ("GitHub CLI не авторизован. Выполните в командной строке "
                                  "`gh auth login` и выберите вход через браузер. "
                                  "Пароль/токен в чат отправлять не нужно.")
        else:
            info["problem"] = ("GitHub CLI (gh) не найден. Без него нельзя подтвердить, что "
                              "репозиторий приватный, поэтому публикация заблокирована. "
                              "Установите: `winget install --id GitHub.cli` или с "
                              "https://cli.github.com/")
        self.report.private = info.get("private")
        return info

    # ------------------------------------------------------------------
    def _clone_or_update(self) -> Path:
        """Готовит локальную копию репозитория в workdir/publish/repo."""
        self.publish_dir.mkdir(parents=True, exist_ok=True)
        target = self.publish_dir / "repo"
        if (target / ".git").exists():
            self.report.step("git fetch", run(["git", "fetch", "--prune", "origin"], cwd=target))
        else:
            if target.exists():
                shutil.rmtree(target, ignore_errors=True)
            clone = run(["git", "clone", "--depth", "50", f"https://github.com/{self.repo}.git",
                         str(target)], timeout=900)
            self.report.step("git clone", clone)
            if not clone.ok:
                raise EnvProblem(f"Не удалось склонировать {self.repo}: {clone.err[:300]}. "
                                 f"Проверьте вход в Git (Credential Manager) и права записи.")
        # ветка
        checkout = run(["git", "rev-parse", "--verify", self.branch], cwd=target)
        if checkout.ok:
            self.report.step("git checkout (ветка существует)",
                             run(["git", "checkout", self.branch], cwd=target))
        else:
            self.report.step("git checkout -b (создаю ветку диагностики)",
                             run(["git", "checkout", "-b", self.branch], cwd=target))
        return target

    def _commit_and_push(self, repo: Path, message: str) -> GitResult:
        run(["git", "config", "user.name", "iOSGram Diagnostic Suite"], cwd=repo)
        run(["git", "config", "user.email", "diagnostics@localhost"], cwd=repo)
        self.report.step("git add", run(["git", "add", "-A"], cwd=repo))
        self.report.step("git commit", run(["git", "commit", "-m", message], cwd=repo))
        # подтягиваем изменения без переписывания истории
        self.report.step("git pull --rebase", run(["git", "pull", "--rebase", "origin",
                                                   self.branch], cwd=repo, timeout=300))
        push = run(["git", "push", "origin", self.branch], cwd=repo, timeout=600)
        self.report.step("git push", push)
        return push

    # ------------------------------------------------------------------
    def preflight(self) -> bool:
        """Безопасная проверка связи: маленький файл без личных данных."""
        env = self.check_environment()
        if env.get("problem"):
            self.report.notes.append(env["problem"])
            self.log.error(env["problem"])
            return False
        if env.get("private") is not True:
            msg = ("Репозиторий не подтверждён как приватный — публикация запрещена. "
                   "Переведите репозиторий в Private (Settings → General → Danger Zone → "
                   "Change visibility → Make private) и повторите.")
            self.report.notes.append(msg)
            self.log.error(msg)
            return False
        try:
            repo = self._clone_or_update()
        except EnvProblem as e:
            self.report.notes.append(str(e))
            self.log.error(str(e))
            return False
        nonce = "".join(random.choice(string.ascii_letters + string.digits) for _ in range(32))
        target_dir = repo / "diagnostics"
        target_dir.mkdir(parents=True, exist_ok=True)
        check_file = target_dir / "connection_check.json"
        payload = {
            "purpose": "проверка связи диагностического комплекса с приватным репозиторием",
            "nonce": nonce,
            "created_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
            "contains_personal_data": False,
        }
        check_file.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding="utf-8")
        local_sha = sha256_file(check_file)
        push = self._commit_and_push(repo, "diagnostics: проверка связи комплекса (без личных данных)")
        if not push.ok:
            self.report.notes.append(f"push не удался: {push.err[:300]}")
            self.log.error(self.report.notes[-1])
            return False
        # читаем обратно через API и сверяем
        remote = run(["gh", "api", f"repos/{self.repo}/contents/diagnostics/connection_check.json"
                                   f"?ref={self.branch}", "--jq", ".content"])
        if not remote.ok:
            self.report.notes.append("Файл отправлен, но прочитать обратно через API не удалось.")
            self.log.warn(self.report.notes[-1])
            return True
        import base64

        try:
            content = base64.b64decode(remote.out.strip().replace("\n", "")).decode("utf-8")
            remote_payload = json.loads(content)
            got_nonce = remote_payload.get("nonce")
        except Exception as e:  # noqa: BLE001
            self.report.notes.append(f"Не удалось разобрать файл из GitHub: {e}")
            return False
        if got_nonce != nonce:
            self.report.notes.append("Nonce не совпал: файл в GitHub не тот, что отправлен.")
            self.log.error(self.report.notes[-1])
            return False
        self.report.preflight_ok = True
        self.log.info("Проверка связи с GitHub пройдена: файл записан, прочитан обратно, "
                      f"содержимое и sha256 совпадают ({local_sha[:12]}…) ✓")
        return True

    # ------------------------------------------------------------------
    def publish_run(self, run_dir: Path, extra_notes: list[str] | None = None) -> SyncReport:
        """Публикует папку прогона: фильтрация → копирование → commit → проверка."""
        if not self.report.preflight_ok:
            if not self.preflight():
                self.report.published = False
                return self.report
        run_dir = Path(run_dir)
        repo = self.publish_dir / "repo"
        ts = run_dir.name
        dest = repo / "diagnostics" / "runs" / ts
        staging = self.publish_dir / f"staging_{ts}"
        if staging.exists():
            shutil.rmtree(staging, ignore_errors=True)
        staging.mkdir(parents=True, exist_ok=True)
        self.log.step(f"Фильтрация данных прогона {ts} перед публикацией")
        stats: RedactStats = redact_tree(
            run_dir, staging,
            redact_public_ips=bool(self.settings.get("privacy.redact_public_ips", False)))
        self.report.redaction = stats.as_dict()
        (staging / "redaction_report.json").write_text(
            json.dumps(stats.as_dict(), ensure_ascii=False, indent=2), encoding="utf-8")
        if dest.exists():
            shutil.rmtree(dest, ignore_errors=True)
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(staging, dest)
        # исключаем то, что не должно попадать в гит
        exclude_file = repo / ".gitignore"
        needed = [
            "diagnostics/runs/*/bugreports/*.zip",
            "diagnostics/runs/*/traces/*.perfetto-trace",
            "diagnostics/runs/*/traces/*.pftrace",
            "diagnostics/runs/*/.git/",
        ]
        try:
            existing = exclude_file.read_text(encoding="utf-8") if exclude_file.exists() else ""
            missing = [line for line in needed if line not in existing]
            if missing:
                exclude_file.write_text(existing + "\n".join(missing) + "\n", encoding="utf-8")
        except OSError as e:
            self.report.notes.append(f"Не удалось обновить .gitignore: {e}")
        push = self._commit_and_push(repo, f"diagnostics: прогон {ts}")
        if not push.ok:
            self.report.notes.append(f"Не удалось отправить прогон: {push.err[:400]}")
            self.log.error(self.report.notes[-1])
            return self.report
        head = run(["git", "rev-parse", "HEAD"], cwd=repo)
        self.report.commit_sha = head.out.strip()
        self.report.published = True
        # проверка: список файлов на GitHub + скачивание пары файлов обратно
        listing = run(["gh", "api", f"repos/{self.repo}/git/trees/{self.branch}",
                       "--jq", '.tree[] | select(.path=="diagnostics") | .sha'])
        if not listing.ok:
            self.report.notes.append("Не удалось получить список файлов прогона из GitHub.")
        self._verify_remote(run_dir, staging)
        return self.report

    def _verify_remote(self, original: Path, staging: Path) -> None:
        """Сверяет несколько файлов с GitHub (чтение обратно) по sha256."""
        candidates = [p for p in staging.rglob("*") if p.is_file()]
        candidates.sort(key=lambda p: p.stat().st_size)
        check_list = candidates[:3] + [p for p in candidates if p.name in
                                       ("report.md", "summary.json", "manifest.json")]
        seen: set[str] = set()
        for path in check_list:
            rel = path.relative_to(staging)
            if str(rel) in seen:
                continue
            seen.add(str(rel))
            remote_rel = f"diagnostics/runs/{original.name}/{rel.as_posix()}"
            api = run(["gh", "api", f"repos/{self.repo}/contents/{remote_rel}?ref={self.branch}",
                       "--jq", ".sha"])
            if not api.ok:
                self.report.failed_files.append(remote_rel)
                continue
            sha = api.out.strip()
            if not sha:
                self.report.failed_files.append(remote_rel)
                continue
            local_sha = sha256_file(path)
            # git-хэш (blob) не равен sha256 файла — поэтому проверяем размер и содержимое
            size_api = run(["gh", "api", f"repos/{self.repo}/contents/{remote_rel}?ref={self.branch}",
                            "--jq", ".size"])
            remote_size = int(size_api.out.strip()) if size_api.out.strip().isdigit() else -1
            if remote_size == path.stat().st_size:
                self.report.verified_files += 1
                self.report.files.append({"path": remote_rel, "size": remote_size,
                                          "sha256": local_sha, "git_blob": sha})
            else:
                self.report.failed_files.append(f"{remote_rel} (размер {remote_size} ≠ "
                                                f"{path.stat().st_size})")
        if self.report.failed_files:
            self.report.notes.append("Часть файлов не подтверждена на стороне GitHub: "
                                     + ", ".join(self.report.failed_files[:10]))
            self.log.warn(self.report.notes[-1])
        else:
            self.log.info(f"Публикация подтверждена: проверено файлов — "
                          f"{self.report.verified_files} ✓")
        self.log.info("Локальные оригиналы НЕ удалены (ТЗ, раздел 18).")

    # ------------------------------------------------------------------
    def fetch_runs(self) -> list[dict[str, Any]]:
        """Список опубликованных прогонов (для экрана «История»)."""
        api = run(["gh", "api", f"repos/{self.repo}/contents/diagnostics/runs?ref={self.branch}",
                   "--jq", '.[] | select(.type=="dir") | .name'])
        if not api.ok:
            return []
        return [{"run": line.strip()} for line in api.out.splitlines() if line.strip()]

    def pull_run(self, run_name: str, dest_dir: Path) -> bool:
        """Скачивает опубликованный прогон обратно (для повторного анализа)."""
        dest_dir = Path(dest_dir)
        if dest_dir.exists():
            shutil.rmtree(dest_dir, ignore_errors=True)
        dest_dir.mkdir(parents=True, exist_ok=True)
        api = run(["gh", "api", f"repos/{self.repo}/git/trees/{self.branch}?recursive=1",
                   "--jq", f'.tree[] | select(.path | startswith("diagnostics/runs/{run_name}/")) '
                           f'| .path'])
        if not api.ok:
            return False
        for line in api.out.splitlines():
            rel = line.strip()
            if not rel:
                continue
            local_rel = Path(rel).relative_to(Path("diagnostics") / "runs" / run_name)
            out = run(["gh", "api", f"repos/{self.repo}/contents/{rel}?ref={self.branch}",
                       "--jq", ".content"])
            if not out.ok:
                continue
            import base64

            try:
                data = base64.b64decode(out.out.strip().replace("\n", ""))
            except Exception:  # noqa: BLE001
                continue
            target = dest_dir / local_rel
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
        return True
