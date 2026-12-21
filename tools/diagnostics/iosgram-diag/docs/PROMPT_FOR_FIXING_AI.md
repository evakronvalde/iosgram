# Что сказать ИИ, который правит приложение

Приложи ZIP из папки `results` (например `20260101-120000-full.zip`) и вставь:

> Это результаты автоматической диагностики iOSgram 34.7 на Samsung Galaxy A55 (SM-A556E, Android 17, One UI 9).
> Начни с `ai_report.md`: там выводы со статусами CONFIRMED / HYPOTHESIS и указателями на код. Затем `summary.json`, `findings.json`,
> `timeline.jsonl` (все события с epoch-временем; logcat в `logs/` тоже в epoch), `scenarios/S*.json` (состояние на каждом шаге), `network/*.json` (стадии DNS/TCP/TLS/WS/MTProto).
> Контекст по коду - `APP_ARCHITECTURE_FOR_AI.md`. Не считай гипотезы фактами; для каждой правки укажи, какой сценарий (S04, S05, ...) должен измениться и как это проверить повторным запуском.
> Ограничения: Private DNS, VPN и root не трогать; пробы без `via=` идут с ПК, пробы через приложение - по adb forward.
