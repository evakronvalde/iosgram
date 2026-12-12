# iOSgram Wrapped — personal Cloudflare Worker

Один личный JSON API для AI Vibe Pack. Модель: **`@cf/zai-org/glm-4.7-flash`**. Платный failover, AI Gateway, KV/R2, prompt logging и хранение запросов отсутствуют.

## Развёртывание за 0 ₽

Нужны Node.js 20+ и личный Cloudflare-аккаунт на Workers Free.

```bash
cd wrapped-worker
npm ci
npx wrangler login
npx wrangler secret put WRAPPED_API_TOKEN
npx wrangler deploy
```

Придумайте длинный случайный токен (например, 32 байта в base64url). Секрет не записывайте в `wrangler.jsonc`, `.env`, Git или скриншоты. После deploy Wrangler покажет `https://<name>.<subdomain>.workers.dev`; этот базовый URL и токен вводятся один раз в настройках iOSgram Wrapped. Токен на телефоне шифруется отдельным ключом AES-256-GCM в Android Keystore.

## Проверки

```bash
npm test
npm run check       # wrangler deploy --dry-run, без публикации
curl -i -H "Authorization: Bearer $WRAPPED_API_TOKEN" https://YOUR-WORKER.workers.dev/health
```

Ожидаемый health-ответ содержит `ok: true`, `contractVersion: 1`, `templateVersion: "wrapped-personal-v2"`, точный `model`, `free_eligible: true` и `paid_failover: false`.

## Контракт и бюджет

- `GET /health` и `POST /v1/analyze` требуют один и тот же Bearer token. Сравнение выполняется через SHA-256 с постоянным временем по дайджестам.
- `POST /v1/analyze` принимает только `application/json`, реальный UTF-8 размер тела — не более **24 КиБ**. `schemas/digest.schema.json` запрещает неперечисленные поля и Telegram IDs/URLs/timestamps; дополнительный semantic guard проверяет календарные даты, уникальные evidence ID, текстовые canary и не более 40 текстовых items.
- Модель получает системную инструкцию и канонический digest; `max_tokens = 1400`, timeout 42 секунды. Не предполагается неподтверждённый параметр отключения reasoning: completion ограничен целиком, а фактические `usage.prompt_tokens` / `completion_tokens` используются для оценки Neurons.
- `schemas/manifest.schema.json` + semantic validation проверяют 1–3 карточки, существующие evidence IDs, hobby-pair типы, текстовые лимиты, палитру и короткие английские Openverse queries. Модель не может вернуть URL изображения или изменить числовой Shared Code.
- Только **malformed JSON** получает одну repair-попытку. Schema mismatch, 401/429, timeout и ошибка платформы не вызывают retry storm; Android остаётся на локальной колоде.
- Мягкий лимит 30 вызовов / 8 000 расчётных Neurons в сутки хранится **в памяти isolate** и является best-effort, а не распределённым счётчиком. Телефон дополнительно ограничивает ручные варианты шестью в день и кэширует manifest в SQLite. Аккаунт-wide hard stop Workers AI Free (10 000 Neurons/сутки) остаётся финальной границей 0 ₽; платный overage не настраивается.
- Тело запроса, ответ модели и Bearer token никогда не пишутся в логи. `observability.enabled = false`. Стандартная платформенная телеметрия Cloudflare не равна хранению в России и не заявляется как таковая.

## Реальный smoke test владельца

Перед выпуском конкретного deploy выполните один запрос со **своим синтетическим** digest из `test/worker.test.js` (не с реальной перепиской), сохраните HTTP status и `usage` из временной локальной диагностики Wrangler, затем удалите диагностический вывод. Это подтверждает доступность модели и фактические Neurons на вашем аккаунте; unit/dry-run тесты не выдают себя за реальный вызов Cloudflare.
