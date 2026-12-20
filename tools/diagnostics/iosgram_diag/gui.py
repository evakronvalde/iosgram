"""Графический интерфейс (Tkinter, без сторонних библиотек).

Задача интерфейса — чтобы человеку не приходилось ничего редактировать руками:
кнопка «Мастер настройки» проводит по шагам, остальные кнопки запускают готовые сценарии
и показывают прогресс/журнал простыми словами.

Безопасность: интерфейс не даёт включить VPN/root/изменение Private DNS — эти действия
запрещены на уровне ядра комплекса (`safety.CommandGuard`), а не только кнопок.
"""

from __future__ import annotations

import queue
import threading
import traceback
from pathlib import Path
from typing import Any, Callable

from . import version as V
from .config import PROFILES, Settings, load_settings
from .errors import EnvProblem, SafeStop, UserAbort
from .interaction import Interaction, Question
from .log import Logger


def _tk():
    import tkinter as tk
    from tkinter import filedialog, messagebox, simpledialog, ttk

    return tk, ttk, filedialog, messagebox, simpledialog


def _open_path(path: Path) -> None:
    import os
    import subprocess
    import sys

    try:
        if os.name == "nt":
            os.startfile(str(path))  # type: ignore[attr-defined]
        elif sys.platform == "darwin":
            subprocess.run(["open", str(path)], check=False)
        else:
            subprocess.run(["xdg-open", str(path)], check=False)
    except OSError:
        pass


class GuiInteraction(Interaction):
    """Диалоги в потоке GUI: вопросы ставятся в очередь, прогон ждёт ответа."""

    def __init__(self, app: "DiagApp") -> None:
        super().__init__()
        self.app = app
        self.headless = False
        self._pending: queue.Queue[tuple[Callable[[], Any], threading.Event, dict[str, Any]]] = \
            queue.Queue()

    # --- уведомления ---------------------------------------------------
    def notify(self, title: str, message: str, level: str = "info") -> None:
        self.log.append(f"{title}: {message}")
        self.app.log_line(f"[{level}] {title}: {message}")

    # --- вопросы в GUI-потоке -----------------------------------------
    def _ask_in_gui(self, fn: Callable[[], Any], timeout_s: float = 900.0) -> Any:
        box: dict[str, Any] = {}
        done = threading.Event()
        self._pending.put((fn, done, box))
        self.app.pump_dialogs()
        if not done.wait(timeout_s):
            return None
        return box.get("result")

    def ask(self, q: Question) -> str | None:
        def run() -> Any:
            tk, ttk, fd, mb, sd = _tk()
            win = self.app.dialog_window(q.title, q.message)
            result: dict[str, Any] = {"value": None}
            for oid, label in q.options or [("ok", "Понятно")]:
                ttk.Button(win, text=label,
                           command=lambda o=oid: (result.update(value=o), win.destroy())
                           ).pack(fill="x", padx=12, pady=3)
            win.wait_window()
            return result["value"]

        return self._ask_in_gui(run)

    def wait_for_user(self, title: str, message: str,
                      verify: Callable[[], bool] | None = None,
                      timeout_s: float = 300.0, poll_s: float = 2.0) -> bool:
        def run() -> Any:
            tk, ttk, fd, mb, sd = _tk()
            win = self.app.dialog_window(title, message + "\n\nСделайте это на телефоне, "
                                                          "затем нажмите кнопку ниже.")
            result: dict[str, Any] = {"value": False}
            ttk.Button(win, text="Готово, проверьте",
                       command=lambda: (result.update(value=True), win.destroy())
                       ).pack(fill="x", padx=12, pady=3)
            ttk.Button(win, text="Пропустить шаг",
                       command=lambda: (result.update(value=False), win.destroy())
                       ).pack(fill="x", padx=12, pady=3)
            win.wait_window()
            return result["value"]

        confirmed = bool(self._ask_in_gui(run, timeout_s=timeout_s + 60))
        if not confirmed:
            self.answers[title] = "пропущено пользователем"
            return False
        if verify is None:
            self.answers[title] = "подтверждено пользователем"
            return True
        import time

        deadline = time.monotonic() + timeout_s
        while time.monotonic() < deadline:
            if self.aborted:
                raise UserAbort("Пользователь остановил прогон")
            try:
                if verify():
                    self.answers[title] = "подтверждено автоматической проверкой"
                    return True
            except Exception:  # noqa: BLE001
                pass
            time.sleep(poll_s)
        self.answers[title] = "не подтверждено за отведённое время"
        return False


class DiagApp:
    def __init__(self, settings: Settings | None = None) -> None:
        tk, ttk, fd, mb, sd = _tk()
        self.tk, self.ttk, self.fd, self.mb, self.sd = tk, ttk, fd, mb, sd
        self.settings = settings or load_settings()
        self.interaction = GuiInteraction(self)
        self.worker: threading.Thread | None = None
        self.runner = None
        self._dialog_queue = self.interaction._pending if hasattr(self.interaction, "_pending") else queue.Queue()
        self._log_queue: queue.Queue[str] = queue.Queue()

        self.root = tk.Tk()
        self.root.title(f"{V.SUITE_NAME} {V.SUITE_VERSION} — iOSGram")
        self.root.geometry("1120x720")
        self.root.minsize(900, 600)
        try:
            self.root.tk.call("tk", "scaling", 1.2)
        except Exception:  # noqa: BLE001
            pass
        self._build_menu()
        self._build_layout()
        self.root.after(200, self._pump)
        self.log_line(f"Комплекс готов. Релиз: {V.RELEASE_NAME} ({V.RELEASE_TAG}).")
        self.log_line("Телефон подключается по USB или Wi-Fi; интерфейс сам всё проверит "
                      "в мастере настройки.")

    # ------------------------------------------------------------------
    def _build_menu(self) -> None:
        tk = self.tk
        menubar = tk.Menu(self.root)
        m_file = tk.Menu(menubar, tearoff=False)
        m_file.add_command(label="Открыть рабочий каталог",
                           command=lambda: _open_path(self.settings.workdir))
        m_file.add_separator()
        m_file.add_command(label="Выход", command=self.root.destroy)
        menubar.add_cascade(label="Файл", menu=m_file)

        m_run = tk.Menu(menubar, tearoff=False)
        for name, prof in PROFILES.items():
            m_run.add_command(label=prof["title"], command=lambda n=name: self.start_run(n))
        menubar.add_cascade(label="Прогон", menu=m_run)

        m_tools = tk.Menu(menubar, tearoff=False)
        m_tools.add_command(label="Проверить среду", command=self.show_doctor)
        m_tools.add_command(label="Калибровка интерфейса (селекторы)",
                            command=self.show_calibrate)
        m_tools.add_command(label="Восстановить состояние", command=self.show_restore)
        m_tools.add_command(label="История прогонов", command=self.show_history)
        m_tools.add_command(label="Сравнить прогоны", command=self.show_compare)
        m_tools.add_separator()
        m_tools.add_command(label="Публикация в приватный GitHub", command=self.show_publish)
        menubar.add_cascade(label="Инструменты", menu=m_tools)

        m_help = tk.Menu(menubar, tearoff=False)
        m_help.add_command(label="Что делает комплекс", command=self.show_about)
        m_help.add_command(label="Документация", command=lambda: _open_path(
            Path(__file__).resolve().parent.parent / "docs"))
        menubar.add_cascade(label="Справка", menu=m_help)
        self.root.config(menu=menubar)

    def _build_layout(self) -> None:
        ttk, tk = self.ttk, self.tk
        top = ttk.Frame(self.root, padding=(12, 10))
        top.pack(fill="x")
        ttk.Label(top, text="Диагностика iOSGram", font=("Segoe UI", 16, "bold")).pack(side="left")
        self.device_label = ttk.Label(top, text="устройство: не проверено", foreground="#555")
        self.device_label.pack(side="right")

        body = ttk.PanedWindow(self.root, orient="horizontal")
        body.pack(fill="both", expand=True, padx=12, pady=(0, 8))

        left = ttk.Frame(body, width=300)
        body.add(left, weight=0)
        right = ttk.Frame(body)
        body.add(right, weight=1)

        self.buttons: list[Any] = []
        def add_btn(text: str, cb: Callable[[], None], hint: str = "", primary: bool = False):
            b = ttk.Button(left, text=text, command=cb)
            b.pack(fill="x", pady=3)
            self.buttons.append(b)
            if hint:
                ttk.Label(left, text=hint, foreground="#666", wraplength=280,
                          justify="left").pack(fill="x", padx=4, pady=(0, 6))

        ttk.Label(left, text="Начало работы", font=("Segoe UI", 10, "bold")).pack(anchor="w", pady=(4, 2))
        add_btn("Мастер настройки", self.show_wizard,
                "Проверит компьютер, найдёт телефон и сохранит настройки. Начните с этого.")
        ttk.Separator(left).pack(fill="x", pady=6)
        ttk.Label(left, text="Прогоны", font=("Segoe UI", 10, "bold")).pack(anchor="w", pady=(2, 2))
        for name, prof in PROFILES.items():
            add_btn(prof["title"], lambda n=name: self.start_run(n))
        ttk.Separator(left).pack(fill="x", pady=6)
        ttk.Label(left, text="Результаты", font=("Segoe UI", 10, "bold")).pack(anchor="w", pady=(2, 2))
        add_btn("История прогонов", self.show_history, "Открыть прошлые отчёты и сравнить.")
        add_btn("Восстановить состояние", self.show_restore,
                "Вернуть настройки WS-прокси/ByeDPI после тестов. Private DNS не трогается.")
        add_btn("Публикация (GitHub)", self.show_publish,
                "Только приватный репозиторий, ветка diagnostics/diag, с фильтрацией секретов.")

        paned = ttk.PanedWindow(right, orient="vertical")
        paned.pack(fill="both", expand=True)

        info = ttk.LabelFrame(paned, text="Что будет сделано", padding=8)
        paned.add(info, weight=0)
        self.plan_text = tk.Text(info, height=6, wrap="word", relief="flat",
                                 background="#f7f7f8")
        self.plan_text.pack(fill="both", expand=True)
        self.plan_text.insert("1.0", self._plan_text("полный"))
        self.plan_text.config(state="disabled")

        log_frame = ttk.LabelFrame(paned, text="Журнал", padding=6)
        paned.add(log_frame, weight=1)
        self.log_text = tk.Text(log_frame, wrap="word", height=18)
        scroll = ttk.Scrollbar(log_frame, command=self.log_text.yview)
        self.log_text.configure(yscrollcommand=scroll.set)
        self.log_text.pack(side="left", fill="both", expand=True)
        scroll.pack(side="right", fill="y")

        status = ttk.Frame(self.root, padding=(12, 0, 12, 10))
        status.pack(fill="x")
        self.progress = ttk.Progressbar(status, maximum=100)
        self.progress.pack(side="left", fill="x", expand=True)
        self.status_label = ttk.Label(status, text="готов к работе", width=34)
        self.status_label.pack(side="left", padx=8)
        self.stop_btn = ttk.Button(status, text="Остановить", command=self.stop_run,
                                   state="disabled")
        self.stop_btn.pack(side="right")

    def _plan_text(self, profile: str) -> str:
        prof = PROFILES.get(profile) or {}
        lines = [prof.get("description", "")]
        lines.append("Комплекс не включает VPN, не использует root, не меняет Private DNS "
                     "и не удаляет данные приложения.")
        return "\n".join(lines)

    # ------------------------------------------------------------------
    def log_line(self, text: str) -> None:
        self._log_queue.put(text)

    def dialog_window(self, title: str, message: str):
        tk, ttk = self.tk, self.ttk
        win = tk.Toplevel(self.root)
        win.title(title[:70] or "Вопрос")
        win.transient(self.root)
        win.grab_set()
        win.geometry("560x320")
        frame = ttk.Frame(win, padding=14)
        frame.pack(fill="both", expand=True)
        ttk.Label(frame, text=title, font=("Segoe UI", 12, "bold"),
                  wraplength=500, justify="left").pack(anchor="w")
        txt = tk.Text(frame, height=8, wrap="word", relief="flat", background="#f7f7f8")
        txt.pack(fill="both", expand=True, pady=8)
        txt.insert("1.0", message)
        txt.config(state="disabled")
        ttk.Button(frame, text="Закрыть", command=win.destroy).pack(anchor="e", pady=(4, 0))
        return win

    def pump_dialogs(self) -> None:
        while True:
            try:
                fn, done, box = self._dialog_queue.get_nowait()
            except queue.Empty:
                return
            try:
                box["result"] = fn()
            except Exception:  # noqa: BLE001
                box["result"] = None
            finally:
                done.set()

    def _pump(self) -> None:
        while True:
            try:
                line = self._log_queue.get_nowait()
            except queue.Empty:
                break
            self.log_text.insert("end", line + "\n")
            self.log_text.see("end")
        self.pump_dialogs()
        self.root.after(200, self._pump)

    def set_progress(self, title: str, fraction: float, status: str = "") -> None:
        self.progress["value"] = max(0.0, min(1.0, fraction)) * 100
        self.status_label.config(text=(title or status)[:40])
        if status:
            self.log_line(f"— {title} ({status})")

    # ------------------------------------------------------------------
    def start_run(self, profile: str, steps: list[str] | None = None) -> None:
        if self.worker and self.worker.is_alive():
            self.mb.showinfo("Уже выполняется", "Дождитесь завершения текущего прогона.")
            return
        from .runner import Runner

        self.settings.set("run.profile", profile)
        self.plan_text.config(state="normal")
        self.plan_text.delete("1.0", "end")
        self.plan_text.insert("1.0", self._plan_text(profile))
        self.plan_text.config(state="disabled")
        self.log_line(f"\n=== Запуск: {PROFILES.get(profile, {}).get('title', profile)} ===")
        runner = Runner(self.settings, self.interaction, progress=self.set_progress)
        self.runner = runner
        self.stop_btn.config(state="normal")
        for b in self.buttons:
            b.config(state="disabled")

        def work() -> None:
            try:
                result = runner.run(steps)
                self._run_finished(result)
            except SafeStop as e:
                self.log_line(f"БЕЗОПАСНАЯ ОСТАНОВКА: {e}")
                self.mb.showwarning("Остановлено по безопасности", str(e))
            except UserAbort:
                self.log_line("Прогон остановлен пользователем.")
            except EnvProblem as e:
                self.log_line(f"Ошибка среды: {e}")
                self.mb.showerror("Не удалось запустить", str(e))
            except Exception as e:  # noqa: BLE001
                self.log_line("Непредвиденная ошибка:\n" + traceback.format_exc())
                self.mb.showerror("Ошибка", f"{type(e).__name__}: {e}")
            finally:
                self.stop_btn.config(state="disabled")
                for b in self.buttons:
                    b.config(state="normal")
                self.status_label.config(text="готов к работе")

        self.worker = threading.Thread(target=work, daemon=True)
        self.worker.start()

    def _run_finished(self, result) -> None:
        counts: dict[str, int] = {}
        for s in result.steps:
            counts[s.status] = counts.get(s.status, 0) + 1
        self.log_line("Прогон завершён: " + ", ".join(f"{k}: {v}" for k, v in counts.items()))
        report = result.run_dir / "report.md"
        if report.exists():
            self.log_line(f"Отчёт: {report}")
            if self.mb.askyesno("Прогон завершён",
                                f"Отчёт готов:\n{report}\n\nОткрыть его сейчас?"):
                _open_path(result.run_dir / "report.html"
                           if (result.run_dir / "report.html").exists() else report)
        else:
            self.mb.showwarning("Прогон завершён без отчёта",
                                "Отчёт не сформирован — смотрите журнал прогона.")
        self.device_label.config(text=f"последний прогон: {result.run_id}")

    def stop_run(self) -> None:
        if self.runner is not None:
            self.interaction.request_abort()
            self.log_line("Запрошена остановка: текущий шаг завершится, состояние будет восстановлено.")

    # ------------------------------------------------------------------
    def show_wizard(self) -> None:
        from .adb import Adb, find_adb
        from .device import DeviceProbe
        from .envcheck import run_env_check

        self.log_line("\n=== Мастер настройки ===")
        report = run_env_check(self.settings)
        bad = [c for c in report.blocking]
        if bad:
            text = "\n".join(f"• {c.title}: {c.detail}\n  → {c.fix}" for c in bad)
            self.mb.showerror("Среда не готова",
                              "Сначала устраните проблемы:\n\n" + text)
            self.show_doctor()
            return
        adb_path = find_adb(self.settings.get("adb.path"))
        if adb_path is None:
            choice = self.mb.askyesno(
                "ADB не найден",
                "Не удалось найти adb.exe автоматически. Выбрать файл вручную?\n"
                "(Обычно он лежит в папке platform-tools.)")
            if not choice:
                return
            picked = self.fd.askopenfilename(title="Выберите adb.exe",
                                             filetypes=[("adb", "adb*.exe"), ("Все файлы", "*.*")])
            if not picked:
                return
            self.settings.save_local({"adb": {"path": picked}})
            self.settings = load_settings()
            adb_path = find_adb(picked)
            if adb_path is None:
                self.mb.showerror("Не найдено", "По этому пути adb не найден.")
                return
        adb = Adb(str(adb_path))
        adb.start_server()
        devices = adb.devices()
        if not devices:
            self.mb.showinfo(
                "Телефон не виден",
                "Проверьте:\n1) кабель и режим «Передача файлов»;\n"
                "2) «Отладка по USB» включена;\n3) на телефоне нажмите «Разрешить».\n\n"
                "После этого запустите мастер снова.")
            return
        online = [d for d in devices if d.get("state") == "device"]
        if not online:
            self.mb.showerror("Устройство не готово",
                              "Устройство видно, но не авторизовано. Подтвердите отладку на телефоне.")
            return
        serial = online[0]["serial"]
        if len(online) > 1:
            serial = self.sd.askstring("Несколько устройств",
                                       "Введите серийный номер нужного:\n" +
                                       "\n".join(d["serial"] for d in online)) or serial
        self.settings.save_local({"adb": {"path": str(adb_path), "serial": serial}})
        self.settings = load_settings()
        self.log_line(f"Устройство: {serial}")

        log = Logger(echo=False)
        adb2 = Adb(str(adb_path), serial=serial, log=log)
        try:
            info = DeviceProbe(adb2, log).collect(V.get_package())
        except EnvProblem as e:
            self.mb.showerror("Не удалось собрать сведения", str(e))
            return
        self.device_label.config(text=f"{info.manufacturer} {info.model} · Android {info.android_release}")
        self.log_line(info.summary_ru().replace("\n", " | "))
        if not info.app_installed:
            self.mb.showerror("Приложение не установлено",
                              "Установите APK iOSGram нужного релиза и запустите мастер снова.")
            return
        if info.app_version_code != V.APP_VERSION_CODE:
            if not self.mb.askyesno(
                    "Версия не совпадает",
                    f"В телефоне версия {info.app_version_code}, ожидалась {V.APP_VERSION_CODE}.\n"
                    "Продолжить?"):
                return
        self.settings.save_local({"device": {"model": info.model,
                                             "android": info.android_release}})
        self.settings = load_settings()
        profile = self._choose_profile_dialog()
        if profile:
            self.settings.save_local({"run": {"profile": profile}})
            self.settings = load_settings()
        if self.mb.askyesno("Настроить публикацию?",
                            "Публиковать результаты в приватный GitHub?\n"
                            "Если нет — всё останется на этом компьютере."):
            repo = self.sd.askstring("Репозиторий", "Введите «владелец/имя» приватного репозитория:")
            if repo:
                self.settings.save_local({"github": {"enabled": True, "repo": repo.strip(),
                                                     "branch": "diagnostics/diag"}})
                self.settings = load_settings()
                self.log_line("Публикация включена. Проверьте `gh auth login`, если ещё не входили.")
        self.mb.showinfo("Готово",
                         "Настройка завершена. Можно запускать диагностику — выберите профиль слева.")
        if profile and self.mb.askyesno("Запустить сейчас?",
                                        f"Запустить профиль «{PROFILES[profile]['title']}»?"):
            self.start_run(profile)

    def _choose_profile_dialog(self) -> str | None:
        tk, ttk = self.tk, self.ttk
        win = tk.Toplevel(self.root)
        win.title("Профиль прогона")
        win.transient(self.root)
        win.grab_set()
        frame = ttk.Frame(win, padding=14)
        frame.pack(fill="both", expand=True)
        ttk.Label(frame, text="Что будем делать?", font=("Segoe UI", 12, "bold")).pack(anchor="w")
        var = tk.StringVar(value=list(PROFILES)[0])
        for name, prof in PROFILES.items():
            ttk.Radiobutton(frame, text=f"{prof['title']} — {prof['description']}",
                            value=name, variable=var, wraplength=620).pack(anchor="w", pady=2)
        result: dict[str, Any] = {"value": None}
        def ok() -> None:
            result["value"] = var.get()
            win.destroy()
        ttk.Button(frame, text="Готово", command=ok).pack(anchor="e", pady=(8, 0))
        win.wait_window()
        return result["value"]

    # ------------------------------------------------------------------
    def show_doctor(self) -> None:
        from .envcheck import run_env_check

        report = run_env_check(self.settings)
        lines = [f"{'✓' if c.ok else '✗'} {c.title}: {c.detail}"
                 + (f"\n   → {c.fix}" if not c.ok and c.fix else "")
                 for c in report.checks]
        self.log_line("\nПроверка среды:\n" + "\n".join(lines))
        self.mb.showinfo("Проверка среды",
                         "\n\n".join(lines) + f"\n\nРабочий каталог: {self.settings.workdir}")

    def show_calibrate(self) -> None:
        self.mb.showinfo(
            "Калибровка интерфейса",
            "Калибровка нужна, если приложение обновилось и комплекс не узнаёт экраны.\n\n"
            "Запустите в командной строке:\n"
            "  python -m iosgram_diag.cli calibrate --write\n\n"
            "Комплекс покажет тексты на экране телефона и предложит добавить правила. "
            "Основной файл селекторов при этом не меняется — правки сохраняются отдельно.")

    def show_history(self) -> None:
        from .compare import digest_run, list_runs

        tk, ttk = self.tk, self.ttk
        runs = list_runs(self.settings.runs_dir, limit=40)
        win = tk.Toplevel(self.root)
        win.title("История прогонов")
        win.geometry("820x480")
        frame = ttk.Frame(win, padding=10)
        frame.pack(fill="both", expand=True)
        if not runs:
            ttk.Label(frame, text=f"Прогонов пока нет.\nКаталог: {self.settings.runs_dir}"
                      ).pack(anchor="w")
            return
        listbox = tk.Listbox(frame, height=16)
        listbox.pack(fill="both", expand=True)
        digests = {}
        for run_dir in runs:
            d = digest_run(run_dir)
            digests[run_dir.name] = (run_dir, d)
            listbox.insert("end", f"{run_dir.name}  ·  {d.profile}  ·  "
                                  f"{'отчёт есть' if d.has_report else 'без отчёта'}")
        btns = ttk.Frame(frame)
        btns.pack(fill="x", pady=6)

        def selected() -> Path | None:
            sel = listbox.curselection()
            if not sel:
                return None
            name = listbox.get(sel[0]).split("  ·  ")[0]
            return digests[name][0]

        def open_report() -> None:
            run_dir = selected()
            if run_dir is None:
                return
            target = run_dir / "report.html"
            if not target.exists():
                target = run_dir / "report.md"
            if target.exists():
                _open_path(target)
            else:
                self.mb.showinfo("Нет отчёта", "В этом прогоне отчёт не формировался.")

        def open_folder() -> None:
            run_dir = selected()
            if run_dir:
                _open_path(run_dir)

        def compare() -> None:
            name = listbox.curselection()
            if not name:
                return
            idx = name[0]
            if idx <= 0:
                self.mb.showinfo("Нужен предыдущий прогон", "Выберите не первый в списке прогон.")
                return
            new_dir = digests[listbox.get(idx).split("  ·  ")[0]][0]
            old_dir = digests[listbox.get(idx - 1).split("  ·  ")[0]][0]
            from .compare import compare_two
            data = compare_two(digest_run(old_dir), digest_run(new_dir))
            out = new_dir / "analysis" / "manual_compare.json"
            out.parent.mkdir(parents=True, exist_ok=True)
            import json
            out.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
            _open_path(out)

        ttk.Button(btns, text="Открыть отчёт", command=open_report).pack(side="left")
        ttk.Button(btns, text="Открыть папку", command=open_folder).pack(side="left", padx=6)
        ttk.Button(btns, text="Сравнить с предыдущим", command=compare).pack(side="left")

    def show_compare(self) -> None:
        from .compare import compare_two, digest_run, list_runs

        runs = list_runs(self.settings.runs_dir, limit=50)
        if len(runs) < 2:
            self.mb.showinfo("Мало данных", "Нужно минимум два прогона.")
            return
        old = self.sd.askstring("Старый прогон", "Имя каталога прогона (было):",
                                initialvalue=runs[1].name)
        new = self.sd.askstring("Новый прогон", "Имя каталога прогона (стало):",
                                initialvalue=runs[0].name)
        if not old or not new:
            return
        data = compare_two(digest_run(self.settings.runs_dir / old),
                           digest_run(self.settings.runs_dir / new))
        import json

        out = self.settings.runs_dir / new / "analysis" / "manual_compare.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
        self.log_line(f"Сравнение сохранено: {out}")
        _open_path(out)

    def show_restore(self) -> None:
        if not self.mb.askyesno(
                "Восстановление",
                "Вернуть настройки WS-прокси и ByeDPI к состоянию до тестов?\n\n"
                "Private DNS комплекс не меняет никогда. Данные приложения не удаляются."):
            return
        dry = not self.mb.askyesno("Режим", "Сначала показать план без изменений?\n"
                                            "«Нет» — сразу восстановить.")
        from .adb import Adb, find_adb
        from .byedpi import ByeDpi
        from .compare import list_runs
        from .nav import Navigator
        from .privatedns import PrivateDns
        from .procs import ProcProbe
        from .restore import Restorer, write_restore_files
        from .selectors import load_selectors
        from .snapshot import StateSnapshot
        from .ui import Ui
        from .wsproxy import WsProxy

        adb_path = find_adb(self.settings.get("adb.path"))
        if not adb_path:
            self.mb.showerror("Нет ADB", "ADB не найден — восстановление невозможно.")
            return
        log = Logger(echo=False)
        interaction = self.interaction
        try:
            adb = Adb(str(adb_path), serial=self.settings.get("adb.serial") or None, log=log)
            if not adb.connected():
                self.mb.showerror("Телефон не подключён", "Подключите устройство и повторите.")
                return
            sel = load_selectors(log)
            ui = Ui(adb, log, pause=float(self.settings.get("ui.pause_s", 0.9)))
            nav = Navigator(adb, ui, sel, log, interaction=interaction)
            procs = ProcProbe(adb, log)
            ws = WsProxy(nav, ui, adb, log, sel, procs=procs)
            bye = ByeDpi(nav, ui, adb, log, sel, procs=procs)
            pdns = PrivateDns(adb, log)
            snapshot = None
            runs = list_runs(self.settings.runs_dir, limit=10)
            for run_dir in runs:
                snap = run_dir / "configurations" / "state_snapshot.json"
                if snap.exists():
                    snapshot = StateSnapshot.load(snap)
                    self.log_line(f"Снимок: {snap}")
                    break
            report = Restorer(adb, log, nav, ws, bye, pdns, procs=procs).run(
                snapshot, dry_run=dry, interaction=interaction)
            _js, md = write_restore_files(report, self.settings.workdir / "restore")
            self.log_line(f"Восстановление: {'успешно' if report.success else 'есть замечания'} → {md}")
            self.mb.showinfo("Восстановление",
                             ("План сохранён: " if dry else "Отчёт: ") + str(md) +
                             ("\n\nИзменения НЕ вносились." if dry else ""))
        except Exception as e:  # noqa: BLE001
            self.log_line(traceback.format_exc())
            self.mb.showerror("Ошибка восстановления", f"{type(e).__name__}: {e}")

    def show_publish(self) -> None:
        from .compare import list_runs
        from .githubsync import GithubSync

        if not self.settings.get("github.enabled", False):
            repo = self.sd.askstring("GitHub", "Включить публикацию? Введите «владелец/имя» "
                                               "приватного репозитория:")
            if not repo:
                return
            self.settings.save_local({"github": {"enabled": True, "repo": repo.strip(),
                                                 "branch": "diagnostics/diag"}})
            self.settings = load_settings()
        log = Logger(echo=False)
        sync = GithubSync(log, self.settings)
        info = sync.check_environment()
        if info.get("problem"):
            self.mb.showerror("Публикация невозможна", info["problem"])
            return
        if info.get("private") is not True:
            self.mb.showerror("Не подтверждено",
                              "Репозиторий не подтверждён как приватный — публикация запрещена.")
            return
        runs = list_runs(self.settings.runs_dir, limit=1)
        if not runs:
            self.mb.showinfo("Нет прогонов", "Сначала выполните диагностику.")
            return
        if not self.mb.askyesno("Публикация",
                                f"Опубликовать прогон «{runs[0].name}» в приватный "
                                f"{self.settings.get('github.repo')}, "
                                f"ветка {self.settings.get('github.branch')}?"):
            return
        report = sync.publish_run(runs[0])
        text = (f"Опубликовано: {'да' if report.published else 'нет'}\n"
                f"commit: {report.commit_sha[:12]}\n"
                f"подтверждено файлов: {report.verified_files}\n" +
                "\n".join(report.notes))
        self.log_line(text)
        (self.mb.showinfo if report.published else self.mb.showwarning)("Публикация", text)

    def show_about(self) -> None:
        self.mb.showinfo(
            "Что делает комплекс",
            "Диагностический комплекс проверяет iOSGram на реальном телефоне:\n\n"
            "• работает ли обход блокировок (WS-прокси, ByeDPI) и на какой стадии ломается сеть;\n"
            "• какие маршруты действительно работают, а какие только выглядят включёнными;\n"
            "• как ведут себя механизмы вместе;\n"
            "• CPU, память, батарея, температура, стабильность;\n"
            "• функциональность приложения и его интерфейс.\n\n"
            "Чего комплекс не делает: не включает VPN, не использует root, не меняет "
            "Private DNS, не удаляет данные приложения, не меняет APK.\n\n"
            f"Версия комплекса: {V.SUITE_VERSION}\n"
            f"Исследуемый релиз: {V.RELEASE_NAME} ({V.RELEASE_TAG}), "
            f"commit {V.RELEASE_COMMIT[:12]}")

    # ------------------------------------------------------------------
    def run(self) -> int:
        self.root.mainloop()
        return 0


def main(settings: Settings | None = None) -> int:
    try:
        app = DiagApp(settings)
    except ModuleNotFoundError:
        print("Tkinter не установлен. Установите Python с поддержкой Tkinter "
              "или используйте консольный режим: python -m iosgram_diag.cli run")
        return 2
    except Exception as e:  # noqa: BLE001 — например, нет графической среды
        print(f"Не удалось открыть окно: {type(e).__name__}: {e}")
        print("Используйте консольный режим: python -m iosgram_diag.cli run")
        return 2
    return app.run()
