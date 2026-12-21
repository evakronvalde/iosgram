"""Загрузка результатов в приватный репозиторий GitHub (ветка diag) через git + GitHub CLI (gh).
Правила: репозиторий должен быть Private; main/master не трогаем; без force-push; секреты не пишем и не логируем;
большие файлы режем на части с манифестом; после push содержимое проверяется обратным чтением."""
import hashlib, json, os, re, shutil, subprocess, sys, time
from .redact import Redactor

PART_BYTES = 40 * 1024 * 1024      # режем всё, что больше 50 МБ (предупреждение GitHub), части по 40 МБ
SPLIT_OVER = 50 * 1024 * 1024
HARD_LIMIT = 100 * 1024 * 1024
TEXT_EXT = (".txt", ".log", ".json", ".jsonl", ".csv", ".md", ".xml", ".html")

INSTALL_HELP = {
    "git": "Git не найден. Скачай: https://git-scm.com/download/win -> установщик -> везде «Next» (настройки по умолчанию) -> «Install». Потом закрой и снова открой программу.",
    "gh": "GitHub CLI (gh) не найден. Самый простой способ - в PowerShell выполни:  winget install --id GitHub.cli  (либо скачай установщик: https://cli.github.com/ -> «Download for Windows»). Потом закрой и снова открой программу.",
}


class UploadError(Exception):
    pass


def sh(args, cwd=None, timeout=300, check=True, env=None):
    e = dict(os.environ); e["GIT_TERMINAL_PROMPT"] = "0"; e["GH_PROMPT_DISABLED"] = "1"
    if env: e.update(env)
    p = subprocess.run(args, cwd=cwd, capture_output=True, timeout=timeout, encoding="utf-8", errors="replace", env=e)
    if check and p.returncode != 0:
        raise UploadError("%s -> код %d: %s" % (" ".join(args[:3]), p.returncode, (p.stderr or p.stdout).strip()[-400:]))
    return p


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for c in iter(lambda: f.read(1 << 20), b""): h.update(c)
    return h.hexdigest()


class Uploader:
    def __init__(self, repo, branch, workdir, log=print, ask=input, local_url=None):
        self.repo, self.branch, self.work, self.log, self.ask = repo, branch, workdir, log, ask
        self.local_url = local_url           # для самопроверки: file:///путь/bare.git (тогда gh не нужен)
        self.url = local_url or "https://github.com/%s.git" % repo

    # ---------- подготовка ----------
    def ensure_tools(self):
        for t in (("git",) if self.local_url else ("git", "gh")):
            if not shutil.which(t): raise UploadError(INSTALL_HELP[t])

    def ensure_auth(self):
        if self.local_url: return
        if sh(["gh", "auth", "status", "-h", "github.com"], check=False).returncode != 0:
            self.log("\nНужно войти в GitHub. Сейчас откроется вход через браузер:\n"
                     "  1) В окне появится одноразовый код (вида ABCD-1234) - скопируй его.\n"
                     "  2) Нажми Enter - откроется браузер; войди в свой аккаунт evakronvalde и вставь код, нажми «Authorize».\n"
                     "  3) Вернись в это окно. Пароли и коды в чат отправлять НЕ нужно.\n")
            r = subprocess.run(["gh", "auth", "login", "--hostname", "github.com", "--git-protocol", "https", "--web"])
            if r.returncode != 0: raise UploadError("Вход в GitHub не завершён.")
        sh(["gh", "auth", "setup-git", "--hostname", "github.com"], check=False)
        me = sh(["gh", "api", "user", "--jq", ".login"]).stdout.strip()
        self.log("GitHub: вход выполнен как %s" % me)
        self.login = me

    def check_repo(self):
        if self.local_url: return {"private": True}
        p = sh(["gh", "repo", "view", self.repo, "--json", "isPrivate,viewerPermission,defaultBranchRef"], check=False)
        if p.returncode != 0:
            raise UploadError("Репозиторий %s недоступен для этого аккаунта: %s\nПроверь название и что ты вошла под нужным аккаунтом (gh auth status)." % (self.repo, (p.stderr or "").strip()[-200:]))
        d = json.loads(p.stdout)
        if not d.get("isPrivate"):
            raise UploadError("Репозиторий %s ПУБЛИЧНЫЙ. Загрузка остановлена. Сделай его Private: GitHub -> репозиторий -> Settings -> внизу «Danger Zone» -> «Change visibility» -> Private. Затем запусти загрузку снова." % self.repo)
        if d.get("viewerPermission") not in ("ADMIN", "WRITE", "MAINTAIN"):
            raise UploadError("Нет прав записи в %s (права: %s)." % (self.repo, d.get("viewerPermission")))
        self.default_branch = (d.get("defaultBranchRef") or {}).get("name", "main")
        self.log("Репозиторий %s: Private, права записи есть." % self.repo)
        return d

    def prepare_clone(self):
        if self.branch in ("main", "master"): raise UploadError("Загрузка в main/master запрещена. Используй ветку diag.")
        remote_has = sh(["git", "ls-remote", "--heads", self.url, self.branch], check=False).stdout.strip() != ""
        if not os.path.isdir(os.path.join(self.work, ".git")):
            os.makedirs(os.path.dirname(self.work) or ".", exist_ok=True)
            self.log("Клонирую репозиторий (облегчённо: только нужные папки)...")
            sh(["git", "clone", "--no-checkout", "--depth", "1", "--filter=blob:none", self.url, self.work], timeout=900)
            sh(["git", "sparse-checkout", "init", "--cone"], cwd=self.work)
            sh(["git", "sparse-checkout", "set", "diagnostics", "tools/diagnostics"], cwd=self.work)
        if remote_has:
            sh(["git", "fetch", "--depth", "1", "origin", self.branch], cwd=self.work, timeout=600)
            sh(["git", "checkout", "-q", "-B", self.branch, "FETCH_HEAD"], cwd=self.work)
            self.log("Ветка %s уже существует - добавляю новый коммит." % self.branch)
        else:
            sh(["git", "checkout", "-q", "-B", self.branch], cwd=self.work)
            self.log("Ветки %s ещё нет - создаю от основной (main не изменяется)." % self.branch)
        # локальная идентификация коммитов (только для этого клона)
        for k, v in (("user.name", getattr(self, "login", None) or "iosgram-diag"), ("user.email", "%s@users.noreply.github.com" % (getattr(self, "login", None) or "iosgram-diag"))):
            if not sh(["git", "config", k], cwd=self.work, check=False).stdout.strip(): sh(["git", "config", k, v], cwd=self.work)

    # ---------- подготовка файлов ----------
    def stage_run(self, run_dir, dest_rel):
        dest = os.path.join(self.work, dest_rel)
        if os.path.exists(dest): shutil.rmtree(dest)
        os.makedirs(dest)
        red = Redactor(True); rescanned = 0; split = []
        for dp, _, fs in os.walk(run_dir):
            for f in fs:
                src = os.path.join(dp, f); rel = os.path.relpath(src, run_dir); out = os.path.join(dest, rel)
                os.makedirs(os.path.dirname(out), exist_ok=True)
                size = os.path.getsize(src)
                if f.lower().endswith(TEXT_EXT) and size < 60 * 1024 * 1024:   # повторная проверка на секреты перед отправкой
                    t = open(src, encoding="utf-8", errors="replace").read(); t2 = red.text(t)
                    if t2 != t: rescanned += 1
                    open(out, "w", encoding="utf-8", newline="\n").write(t2)
                elif size > SPLIT_OVER:
                    split.append(self._split(src, out))
                else:
                    shutil.copy2(src, out)
        info = {"extra_redactions_before_upload": dict(red.counts), "files_changed_by_rescan": rescanned, "split_files": split}
        json.dump(info, open(os.path.join(dest, "UPLOAD_INFO.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        return info

    def _split(self, src, out):
        parts = []; total = sha256_file(src); n = 0
        with open(src, "rb") as f:
            while True:
                chunk = f.read(PART_BYTES)
                if not chunk: break
                n += 1; pn = "%s.part%03d" % (out, n); open(pn, "wb").write(chunk)
                parts.append({"file": os.path.basename(pn), "sha256": hashlib.sha256(chunk).hexdigest(), "bytes": len(chunk)})
        man = {"original": os.path.basename(src), "sha256": total, "parts": parts,
               "restore": "Windows: copy /b %s.part* %s   |   Linux/macOS: cat %s.part* > %s" % (os.path.basename(out), os.path.basename(src), os.path.basename(out), os.path.basename(src))}
        json.dump(man, open(out + ".SPLIT.json", "w", encoding="utf-8"), indent=1)
        return man["original"]

    def stage_tool(self, tool_root):
        dest = os.path.join(self.work, "tools", "diagnostics", "iosgram-diag")
        if os.path.exists(dest): shutil.rmtree(dest)
        shutil.copytree(tool_root, dest, ignore=shutil.ignore_patterns("results", "__pycache__", "gh_repo", "state*.json", "platform-tools", "*.zip"))

    # ---------- commit / push / verify ----------
    def commit_push(self, message):
        paths = [x for x in ("diagnostics", "tools/diagnostics") if os.path.exists(os.path.join(self.work, x))]
        sh(["git", "add", "-A", "--"] + paths, cwd=self.work)
        if sh(["git", "status", "--porcelain"], cwd=self.work).stdout.strip() == "":
            self.log("Эти файлы уже есть в ветке %s - повторная загрузка не нужна." % self.branch)
            return sh(["git", "rev-parse", "HEAD"], cwd=self.work).stdout.strip()
        big = [p for p in self._big_files() if p[1] > HARD_LIMIT]
        if big: raise UploadError("Файлы больше 100 МБ не могут быть загружены: %s" % big[:3])
        sh(["git", "commit", "-q", "-m", message], cwd=self.work)
        p = sh(["git", "push", "-q", "-u", "origin", self.branch], cwd=self.work, timeout=1800, check=False)
        if p.returncode != 0:           # ветка ушла вперёд: подтягиваем БЕЗ force и повторяем
            self.log("Push отклонён, подтягиваю изменения ветки (rebase, без force)...")
            sh(["git", "pull", "--rebase", "origin", self.branch], cwd=self.work, timeout=600)
            sh(["git", "push", "-q", "-u", "origin", self.branch], cwd=self.work, timeout=1800)
        return sh(["git", "rev-parse", "HEAD"], cwd=self.work).stdout.strip()

    def _big_files(self):
        res = []
        for dp, _, fs in os.walk(os.path.join(self.work, "diagnostics")):
            for f in fs: res.append((os.path.join(dp, f), os.path.getsize(os.path.join(dp, f))))
        return res

    def verify(self, sha, rel_file, expect_sha256):
        remote = sh(["git", "ls-remote", self.url, "refs/heads/" + self.branch]).stdout.split()
        if not remote or remote[0] != sha: raise UploadError("Проверка: коммит %s не найден на удалённой стороне в ветке %s." % (sha[:8], self.branch))
        if self.local_url:
            sh(["git", "fetch", "-q", "--depth", "1", "origin", self.branch], cwd=self.work)
            data = subprocess.run(["git", "show", "FETCH_HEAD:" + rel_file], cwd=self.work, capture_output=True).stdout
            ok = hashlib.sha256(data).hexdigest() == expect_sha256
        else:
            p = subprocess.run(["gh", "api", "-H", "Accept: application/vnd.github.raw", "repos/%s/contents/%s?ref=%s" % (self.repo, rel_file, self.branch)], capture_output=True)
            ok = p.returncode == 0 and hashlib.sha256(p.stdout).hexdigest() == expect_sha256
        if not ok: raise UploadError("Проверка: файл %s на GitHub не совпал по SHA-256." % rel_file)
        return True

    # ---------- сценарии верхнего уровня ----------
    def safe_test(self):
        """Тестовый файл без личных данных: commit -> push -> чтение обратно -> сверка SHA-256."""
        stamp = time.strftime("%Y%m%d-%H%M%S"); rel = "diagnostics/_connectivity_test/test-%s.txt" % stamp
        body = ("iosgram-diag connectivity test %s\nнет личных данных\n" % stamp).encode("utf-8")
        p = os.path.join(self.work, rel); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "wb").write(body)
        sha = self.commit_push("diag: тест подключения %s" % stamp)
        self.verify(sha, rel, hashlib.sha256(body).hexdigest())
        self.log("Тест записи/чтения пройден (commit %s, SHA-256 файла совпал)." % sha[:8])
        return sha

    def upload_run(self, run_dir, tool_root=None, with_tool=True):
        name = os.path.basename(run_dir.rstrip("/\\")); dest_rel = "diagnostics/runs/%s" % name
        info = self.stage_run(run_dir, dest_rel)
        if with_tool and tool_root and not os.path.isdir(os.path.join(self.work, "tools", "diagnostics", "iosgram-diag")): self.stage_tool(tool_root)
        sha = self.commit_push("diag: результаты %s" % name)
        check_rel = dest_rel + "/summary.json"
        self.verify(sha, check_rel, sha256_file(os.path.join(self.work, check_rel)))
        web = "https://github.com/%s" % self.repo
        return {"commit": sha, "dir_url": "%s/tree/%s/%s" % (web, self.branch, dest_rel), "commit_url": "%s/commit/%s" % (web, sha), "report_raw": "%s/blob/%s/%s/ai_report.md" % (web, self.branch, dest_rel), **info}


def full_upload(repo, branch, run_dir, tool_root, workdir, log=print, local_url=None, do_test=True):
    u = Uploader(repo, branch, workdir, log=log, local_url=local_url)
    u.ensure_tools(); u.ensure_auth(); u.check_repo(); u.prepare_clone()
    if do_test: u.safe_test()
    res = u.upload_run(run_dir, tool_root)
    return res
