# Структура результатов (results/<дата>-<режим>/)
- `ai_report.md` - главный отчёт; `summary.json` - кратко; `findings.json` - находки (id, severity, status, evidence, code_pointers, repro)
- `meta.json` - устройство, версия, транспорт ADB, сдвиг часов; `private_dns_before/after.json`; `changes.log` - журнал изменений
- `timeline.jsonl` - события: action, scenario_start/end, pid_changed, probe_start/done, change, adb_lost/adb_reconnected
- `scenarios/*.json` - на шаг: pids, порты (ws_proxy, byedpi), listeners, conn_summary (класс адреса/состояние), потоки, память, пробы, окно метрик
- `network/*.json` - пробы: stages[{stage,ok,ms,err}], failed_stage, hint (гипотеза)
- `snapshots/*.json`; `performance/perf_samples.csv|stress.json|gfxinfo.json`; `logs/logcat_{proxy,errors,app,network}.txt`, `app_events.json`
- `byedpi/sweep_pc.json`, `device_verify.json`; `traces/*.pftrace`; `MANIFEST.json` (sha256 всех файлов)
