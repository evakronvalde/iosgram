import test, { beforeEach } from "node:test";
import assert from "node:assert/strict";
import worker, { MODEL, _test } from "../src/index.js";

const TOKEN = "test-only-token-with-at-least-32-chars";
const digest = {
  schema_version: 1,
  request_kind: "duet_vibe",
  prompt_version: "wrapped-personal-v2",
  locale: "ru-RU",
  period: { from: "2026-01-01", to: "2026-12-12", complete_year: false },
  coverage: { eligible_dialogs: 20, completed_dialogs: 18, has_gaps: true, pair_active_days: 47 },
  stats: { own_messages: 18420, active_sent_days: 211, night_ratio: 0.38, average_message_chars: 42 },
  evidence: [
    { id: "S1", type: "ratio", key: "night_own_messages", value: 0.38, sample_n: 18420 },
    { id: "A1", type: "interest_a", label: "Трейлраннинг", visibility: "public_catalog", strength: 0.82 },
    { id: "B1", type: "interest_b", label: "Марафон", visibility: "public_catalog", strength: 0.64 },
    { id: "P1", type: "shared_phrase", text: "ну это уже классика", a_uses: 4, a_days: 3, b_uses: 3, b_days: 2 },
    { id: "GM1", type: "track", artist: "Deftones", title: "Change (In the House of Flies)", visibility: "public_catalog", qualified_plays: 11, source: "player" },
    { id: "U07", type: "utterance", side: "A", month: "2026-09", text: "План на выходные: сначала десятка, потом никаких планов." },
    { id: "U12", type: "utterance", side: "B", month: "2026-09", text: "Сначала кофе, потом уже спасаем маршрут через 4 часа." },
  ],
  requested_outputs: ["hobby_matches", "aesthetic", "roast"],
  creative_variant: 0,
};

const manifest = {
  schemaVersion: 1,
  coverTagline: "Год ночных маршрутов и красивых спойлеров",
  rhythmName: "Полуночный спринтер",
  portraitTitle: "Архитектор спонтанных маршрутов",
  hobbyMatches: [{ left: "A1", right: "B1", label: "бег и длинные дистанции", confidence: 0.86, evidence: ["A1", "B1"] }],
  cards: [{
    kind: "duet_vibe",
    title: "Неоновый романтизм 2049-го",
    copy: "Тихие плейлисты, поздние сообщения и внезапные планы на выходные собрались в один маршрут.",
    evidence: ["S1", "GM1", "U07"],
    visual: { queries: ["neon rain", "night train"], fallbackQueries: ["train window"], moodTerms: ["cinematic"], palette: ["#102A3D", "#B8A1FF"], avoid: ["text", "watermark"] },
  }],
  roast: { text: "Твой главный режим продуктивности — сначала никаких планов, зато сразу целый маршрут.", evidence: ["U07", "U12"] },
};

function envWith(run) {
  return { WRAPPED_API_TOKEN: TOKEN, AI: { run } };
}

function request(body = digest, token = TOKEN) {
  return new Request("https://worker.example/v1/analyze", {
    method: "POST",
    headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
    body: JSON.stringify(body),
  });
}

beforeEach(() => _test.resetBudget());

test("strict digest and manifest accept the synthetic contract", () => {
  assert.equal(_test.validDigest(digest), true);
  assert.equal(_test.validManifest(manifest, digest), true);
  assert.equal(_test.safeQuery("night train"), true);
  assert.equal(_test.safeQuery("sad digital nomad energy"), false);
  assert.equal(_test.safeQuery("night train window neon rain"), false);
});

test("health requires Bearer and advertises the free model without secrets", async () => {
  const env = envWith(async () => ({ response: JSON.stringify(manifest) }));
  assert.equal((await worker.fetch(new Request("https://worker.example/health"), env)).status, 401);
  const response = await worker.fetch(new Request("https://worker.example/health", { headers: { authorization: `Bearer ${TOKEN}` } }), env);
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.model, MODEL);
  assert.equal(body.free_eligible, true);
  assert.equal(JSON.stringify(body).includes(TOKEN), false);
});

test("wrong or missing token is always 401", async () => {
  const env = envWith(async () => { throw new Error("must not run"); });
  assert.equal((await worker.fetch(request(digest, "wrong-token-wrong-token"), env)).status, 401);
  assert.equal((await worker.fetch(request(digest, ""), env)).status, 401);
});

test("canary PII, extra fields, unknown evidence and long queries fail closed", async () => {
  for (const canary of [
    "Пиши на test@example.com завтра",
    "Мой диагноз депрессия не обсуждаем",
    "Ссылка https://example.com/private",
    "Паспорт 4111 1111 1111 1111 секретно",
  ]) {
    const bad = structuredClone(digest);
    bad.evidence.find((e) => e.id === "U07").text = canary;
    assert.equal(_test.validDigest(bad), false, canary);
    const response = await worker.fetch(request(bad), envWith(async () => { throw new Error("must not run"); }));
    assert.equal(response.status, 422);
  }
  const extra = structuredClone(digest);
  extra.dialog_id = 123;
  assert.equal(_test.validDigest(extra), false);
  const hallucinated = structuredClone(manifest);
  hallucinated.cards[0].evidence = ["U99"];
  assert.equal(_test.validManifest(hallucinated, digest), false);
  const longQuery = structuredClone(manifest);
  longQuery.cards[0].visual.queries = ["night train window neon rain"];
  assert.equal(_test.validManifest(longQuery, digest), false);
});

test("valid model output is bounded and returned without request logging or storage", async () => {
  let calls = 0;
  const response = await worker.fetch(request(), envWith(async (model, options) => {
    calls++;
    assert.equal(model, MODEL);
    assert.equal(options.max_tokens, 1400);
    assert.ok(options.messages[1].content.includes("U07"));
    return { response: JSON.stringify(manifest), usage: { prompt_tokens: 1200, completion_tokens: 500 } };
  }));
  assert.equal(response.status, 200);
  assert.equal(calls, 1);
  const body = await response.json();
  assert.deepEqual(body, { model: MODEL, manifest });
});

test("malformed JSON gets exactly one repair; schema failure gets none", async () => {
  let calls = 0;
  const repaired = await worker.fetch(request(), envWith(async () => {
    calls++;
    return { response: calls === 1 ? "{broken" : JSON.stringify(manifest) };
  }));
  assert.equal(repaired.status, 200);
  assert.equal(calls, 2);

  calls = 0;
  const invalid = structuredClone(manifest);
  invalid.cards[0].evidence = ["DOES_NOT_EXIST"];
  const rejected = await worker.fetch(request(), envWith(async () => {
    calls++;
    return { response: JSON.stringify(invalid) };
  }));
  assert.equal(rejected.status, 502);
  assert.equal(calls, 1);
});

test("quota stops immediately with no paid failover or repair", async () => {
  let calls = 0;
  const response = await worker.fetch(request(), envWith(async () => {
    calls++;
    const error = new Error("Workers AI free neurons quota exceeded");
    error.status = 429;
    throw error;
  }));
  assert.equal(response.status, 429);
  assert.equal(calls, 1);
});
