package org.telegram.ui.iosgram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Multi-provider free-tier LLM client for Wrapped v3 with seamless automatic fallback.
 *
 * <p>Every outgoing request is gated by {@link IosgramWrappedCore.FreeTierGuard#isAllowed}
 * (strictly $0 / 0 RUB permanent free tiers only — zero paid endpoints, zero search grounding,
 * hard freeze on HTTP 402, Retry-After cooldown on HTTP 429). When no keys are configured or
 * all free providers are exhausted/offline, cleanly returns the evidence-backed
 * {@link IosgramWrappedNarrative.LocalNarrativeFallback}.
 */
public final class IosgramWrappedLlm {

    private static final int CONNECT_TIMEOUT_MS = 18_000;
    private static final int READ_TIMEOUT_MS = 180_000;
    private static final int TLDR_READ_TIMEOUT_MS = 45_000;
    private static final int MAX_RESP_BYTES = 2 * 1024 * 1024;
    /** Z.AI free tier (glm-4.7-flash) enforces concurrency=1 (HTTP 429 / code 1302 on parallel calls). */
    private static final Object ZAI_LOCK = new Object();
    /** Dedicated bounded executor for compact TL;DR HTTP calls so they never stall Utilities.globalQueue. */
    private static final java.util.concurrent.ExecutorService TLDR_EXECUTOR =
        java.util.concurrent.Executors.newFixedThreadPool(2, r -> {
            final Thread th = new Thread(r, "iosgram-ai-tldr");
            th.setDaemon(true);
            th.setPriority(Thread.NORM_PRIORITY - 1);
            return th;
        });

    public static void runTldrAsync(Runnable task) {
        if (task != null) TLDR_EXECUTOR.execute(task);
    }

    public interface StatusCallback {
        void onStatus(String message);
    }

    public static final class GenerationResult {
        public final IosgramWrappedNarrative.WrappedNarrativeV1 narrative;
        public final String providerId;
        public final String modelId;
        public final boolean usedCloudAi;
        public final String note;

        GenerationResult(IosgramWrappedNarrative.WrappedNarrativeV1 narrative, String providerId,
                         String modelId, boolean usedCloudAi, String note) {
            this.narrative = narrative;
            this.providerId = providerId;
            this.modelId = modelId;
            this.usedCloudAi = usedCloudAi;
            this.note = note;
        }
    }

    private IosgramWrappedLlm() {
    }

    public static GenerationResult generate(IosgramWrappedCore.SummaryInput input,
                                            IosgramWrappedCore.WrappedSummaryV1 summary,
                                            boolean ru,
                                            AtomicBoolean cancelled,
                                            StatusCallback cb) {
        final IosgramWrappedNarrative.WrappedNarrativeV1 local =
            IosgramWrappedNarrative.LocalNarrativeFallback.build(input, summary);

        if (!IosgramWrappedSecrets.isAiEnabled() || !IosgramWrappedSecrets.hasAnyLlmKey()) {
            return new GenerationResult(local, "local", "local-deterministic", false, "no_key");
        }
        if (summary.eligibleCards.isEmpty()) {
            return new GenerationResult(local, "local", "local-deterministic", false, "empty");
        }

        final int[] runReqs = new int[1];
        final String sysPrompt = IosgramWrappedNarrative.PromptBuilder.systemPrompt(ru);
        final StringBuilder diagLog = new StringBuilder();

        for (IosgramWrappedCore.ProviderSpec spec : IosgramWrappedCore.FreeTierGuard.DEFAULT_CHAIN) {
            if (cancelled != null && cancelled.get()) break;
            if (!IosgramWrappedSecrets.isProviderConfigured(spec.providerId)) continue;
            if (IosgramWrappedSecrets.isFrozen402(spec.providerId)) {
                appendDiag(diagLog, spec.modelId + ": frozen (HTTP 402)");
                continue;
            }
            final long cdMs = IosgramWrappedSecrets.getCooldownRemainingMs(spec.providerId);
            if (cdMs > 0L) {
                appendDiag(diagLog, spec.modelId + ": cooldown " + Math.max(1L, cdMs / 1000L) + "s");
                continue;
            }
            if (!IosgramWrappedCore.FreeTierGuard.isWithinQuota(runReqs[0], IosgramWrappedSecrets.getDailyRequestsUsed(), false)) {
                appendDiag(diagLog, "daily/run quota reached");
                break;
            }
            if (!canUseProvider(spec, summary.estimatedTokens, 5500, false, runReqs[0])) {
                appendDiag(diagLog, spec.modelId + ": provider quota reached");
                continue;
            }

            if (cb != null) {
                cb.onStatus(ru
                    ? ("ИИ-анализ (" + spec.modelId + ")…")
                    : ("AI analysis (" + spec.modelId + ")…"));
            }

            final IosgramWrappedCore.WrappedSummaryV1 activeSummary = spec.requiresBatching
                ? IosgramWrappedCore.SummaryBuilder.buildCompactForSmallModel(input)
                : summary;
            final StringBuilder attemptDiag = new StringBuilder();
            final String[] finishReasonOut = new String[1];
            IosgramWrappedNarrative.WrappedNarrativeV1 candidate;
            if (spec.requiresBatching && activeSummary.eligibleCards.size() > 6) {
                candidate = runBatched(spec, sysPrompt, activeSummary, ru, cancelled, runReqs, cb, attemptDiag);
            } else {
                final boolean isGemini = IosgramWrappedCore.FreeTierGuard.P_GEMINI.equals(spec.providerId);
                final int fullMaxTokens = isGemini ? 32768 : 16384;
                final String userPrompt = IosgramWrappedNarrative.PromptBuilder.userPromptFull(activeSummary);
                final String raw = callProvider(spec, sysPrompt, userPrompt, fullMaxTokens, runReqs, attemptDiag, finishReasonOut);
                candidate = raw != null ? IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(raw) : null;
                if (raw != null && candidate == null) {
                    appendDiag(attemptDiag, "json_parse_fail" + (finishReasonOut[0] != null ? (" finish=" + finishReasonOut[0]) : "")
                        + " len=" + raw.length());
                }
                // Automatic 2-half retry if a full response was truncated by MAX_TOKENS
                if ((candidate == null || candidate.cards.isEmpty())
                        && "MAX_TOKENS".equalsIgnoreCase(finishReasonOut[0])
                        && summary.eligibleCards.size() > 8
                        && (cancelled == null || !cancelled.get())
                        && canUseProvider(spec, summary.estimatedTokens, 4500, false, runReqs[0])) {
                    candidate = runTwoHalves(spec, sysPrompt, summary, cancelled, runReqs, attemptDiag);
                }
            }

            if (candidate == null || candidate.cards.isEmpty()) {
                appendDiag(diagLog, spec.modelId + ": " + (attemptDiag.length() > 0 ? attemptDiag.toString() : "empty"));
                continue;
            }

            // Validate strictly BEFORE accepting or running image searches
            IosgramWrappedNarrative.ValidationReport rep =
                IosgramWrappedNarrative.NarrativeValidator.validate(candidate, summary);

            // At most 1 targeted repair call for bad cards
            if ((!rep.repairCardIds.isEmpty() || !rep.invalidCardIds.isEmpty())
                    && (cancelled == null || !cancelled.get())
                    && !spec.requiresBatching
                    && canUseProvider(spec, summary.estimatedTokens, 3500, false, runReqs[0])) {
                final List<String> toFix = new ArrayList<>();
                toFix.addAll(rep.repairCardIds);
                toFix.addAll(rep.invalidCardIds);
                final String repairPrompt = IosgramWrappedNarrative.PromptBuilder.userPromptRepair(summary, toFix, rep.warnings);
                final String rawFix = callProvider(spec, sysPrompt, repairPrompt, 6144, runReqs, null, null);
                final IosgramWrappedNarrative.WrappedNarrativeV1 fixed =
                    rawFix != null ? IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(rawFix) : null;
                if (fixed != null && !fixed.cards.isEmpty()) {
                    IosgramWrappedNarrative.NarrativeValidator.validate(fixed, summary);
                    for (IosgramWrappedNarrative.CardNarrative fc : fixed.cards) {
                        replaceOrAddCard(candidate, fc);
                    }
                    rep = IosgramWrappedNarrative.NarrativeValidator.validate(candidate, summary);
                }
            }

            // Lightweight follow-up call if the model omitted AI quiz or quote picks
            final boolean needQuotes = !input.quoteCandidates.isEmpty() && candidate.topQuotes.isEmpty();
            if ((candidate.quiz.isEmpty() || needQuotes)
                    && (cancelled == null || !cancelled.get())
                    && !spec.requiresBatching
                    && canUseProvider(spec, activeSummary.estimatedTokens, 4096, false, runReqs[0])) {
                if (cb != null) {
                    cb.onStatus(ru ? "ИИ-квиз, цитаты и обложка…" : "Generating AI quiz & quotes…");
                }
                final String exPrompt = IosgramWrappedNarrative.PromptBuilder.userPromptExtrasOnly(activeSummary);
                final String rawEx = callProvider(spec, sysPrompt, exPrompt, 6144, runReqs, null, null);
                final IosgramWrappedNarrative.WrappedNarrativeV1 ex =
                    rawEx != null ? IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(rawEx) : null;
                if (ex != null) {
                    mergeExtras(candidate, ex, false);
                    rep = IosgramWrappedNarrative.NarrativeValidator.validate(candidate, summary);
                }
            }

            // Fill any still-missing or unrepairable card cleanly from deterministic local fallback
            int localFilled = 0;
            for (String cid : summary.eligibleCards) {
                if (rep.repairCardIds.contains(cid) || candidate.findCard(cid) == null) {
                    final IosgramWrappedNarrative.CardNarrative lc = local.findCard(cid);
                    if (lc != null) {
                        replaceOrAddCard(candidate, lc);
                        localFilled++;
                    }
                }
            }
            mergeExtras(candidate, local, false);
            if ("n".equals(candidate.detectedGender) && !"n".equals(input.gender)) {
                candidate.detectedGender = input.gender;
            }
            candidate.year = input.year;
            candidate.sourceMode = "ai_" + spec.providerId;
            candidate.modelUsed = spec.modelId;
            // Re-order cards to match eligibleCards narrative order
            reorderCards(candidate, summary.eligibleCards);

            final int aiKept = Math.max(0, candidate.cards.size() - localFilled);
            IosgramWrappedSecrets.setLastAiModel(spec.modelId);
            IosgramWrappedSecrets.setLastAiDiag(spec.modelId + ": OK (" + aiKept + "/" + candidate.cards.size()
                + " AI, quiz=" + candidate.quiz.size() + ", quotes=" + candidate.topQuotes.size()
                + ", g=" + candidate.detectedGender
                + (finishReasonOut[0] != null ? ", finish=" + finishReasonOut[0] : "") + ")");
            return new GenerationResult(candidate, spec.providerId, spec.modelId, true, "ok");
        }

        final String diagSummary = diagLog.length() > 0 ? diagLog.toString() : "no_eligible_provider";
        IosgramWrappedSecrets.setLastAiModel("");
        IosgramWrappedSecrets.setLastAiDiag(diagSummary);
        return new GenerationResult(local, "local", "local-deterministic", false, diagSummary);
    }

    public static IosgramWrappedNarrative.CardNarrative regenerateSingleCard(
            String cardId,
            IosgramWrappedCore.SummaryInput input,
            IosgramWrappedCore.WrappedSummaryV1 summary,
            boolean ru,
            AtomicBoolean cancelled) {
        final IosgramWrappedNarrative.CardNarrative local =
            IosgramWrappedNarrative.LocalNarrativeFallback.buildSingleCard(cardId, input, summary);
        if (!IosgramWrappedSecrets.isAiEnabled() || !IosgramWrappedSecrets.hasAnyLlmKey()) {
            return local;
        }
        final int[] runReqs = new int[1];
        final String sysPrompt = IosgramWrappedNarrative.PromptBuilder.systemPrompt(ru);
        final String userPrompt = IosgramWrappedNarrative.PromptBuilder.userPromptSubset(
            summary, Collections.singletonList(cardId), false);

        final StringBuilder regenDiag = new StringBuilder();
        for (IosgramWrappedCore.ProviderSpec spec : IosgramWrappedCore.FreeTierGuard.DEFAULT_CHAIN) {
            if (cancelled != null && cancelled.get()) break;
            if (!canUseProvider(spec, summary.estimatedTokens, 1600, true, runReqs[0])) continue;
            final String raw = callProvider(spec, sysPrompt, userPrompt, 4096, runReqs, regenDiag, null);
            final IosgramWrappedNarrative.WrappedNarrativeV1 parsed =
                raw != null ? IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(raw) : null;
            if (parsed != null) {
                final IosgramWrappedNarrative.ValidationReport rep =
                    IosgramWrappedNarrative.NarrativeValidator.validate(parsed, summary);
                final IosgramWrappedNarrative.CardNarrative found = parsed.findCard(cardId);
                if (found != null && !rep.repairCardIds.contains(cardId)) {
                    return found;
                }
            }
        }
        if (regenDiag.length() > 0) {
            IosgramWrappedSecrets.setLastAiDiag("regen(" + cardId + "): " + regenDiag.toString());
        }
        return local;
    }

    /**
     * Additive generation of missing New Year vibe & typology cards without touching any
     * previously created cards, cover, quiz, or poster copy.
     */
    public static List<IosgramWrappedNarrative.CardNarrative> generateTypologyAddon(
            List<String> missingIds,
            IosgramWrappedCore.SummaryInput input,
            IosgramWrappedCore.WrappedSummaryV1 summary,
            boolean ru,
            AtomicBoolean cancelled,
            StatusCallback cb) {
        final List<IosgramWrappedNarrative.CardNarrative> result = new ArrayList<>();
        if (missingIds == null || missingIds.isEmpty()) return result;

        final Map<String, IosgramWrappedNarrative.CardNarrative> byId = new LinkedHashMap<>();
        if (IosgramWrappedSecrets.isAiEnabled() && IosgramWrappedSecrets.hasAnyLlmKey()) {
            final int[] runReqs = new int[1];
            final String sysPrompt = IosgramWrappedNarrative.PromptBuilder.systemPrompt(ru);
            final String userPrompt = IosgramWrappedNarrative.PromptBuilder.userPromptTypologyAddon(summary, missingIds);
            for (IosgramWrappedCore.ProviderSpec spec : IosgramWrappedCore.FreeTierGuard.DEFAULT_CHAIN) {
                if (cancelled != null && cancelled.get()) break;
                if (!canUseProvider(spec, summary.estimatedTokens, 3600, true, runReqs[0])) continue;
                if (cb != null) {
                    cb.onStatus(ru ? ("Подбираем типологию (" + spec.displayLabel + ")…")
                        : ("Generating typology (" + spec.displayLabel + ")…"));
                }
                final String raw = callProvider(spec, sysPrompt, userPrompt, 8192, runReqs, null, null);
                final IosgramWrappedNarrative.WrappedNarrativeV1 parsed =
                    raw != null ? IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(raw) : null;
                if (parsed != null && !parsed.cards.isEmpty()) {
                    IosgramWrappedNarrative.NarrativeValidator.validate(parsed, summary);
                    for (String id : missingIds) {
                        if (byId.containsKey(id)) continue;
                        final IosgramWrappedNarrative.CardNarrative found = parsed.findCard(id);
                        if (found != null && !found.title.trim().isEmpty() && found.body.trim().length() >= 12) {
                            byId.put(id, found);
                        }
                    }
                    if (byId.size() >= missingIds.size()) break;
                }
            }
        }
        // Fill any still-missing card with the deterministic local fallback so the user always gets all 3
        for (String id : missingIds) {
            IosgramWrappedNarrative.CardNarrative card = byId.get(id);
            if (card == null) {
                card = IosgramWrappedNarrative.LocalNarrativeFallback.buildSingleCard(id, input, summary);
            }
            if (card != null) {
                result.add(card);
            }
        }
        return result;
    }

    private static IosgramWrappedNarrative.WrappedNarrativeV1 runTwoHalves(
            IosgramWrappedCore.ProviderSpec spec, String sysPrompt,
            IosgramWrappedCore.WrappedSummaryV1 summary,
            AtomicBoolean cancelled, int[] runReqs, StringBuilder diagOut) {
        final List<String> all = summary.eligibleCards;
        final int mid = (all.size() + 1) / 2;
        final IosgramWrappedNarrative.WrappedNarrativeV1 merged = new IosgramWrappedNarrative.WrappedNarrativeV1();
        merged.year = summary.year;
        for (int b = 0; b < 2 && (cancelled == null || !cancelled.get()); b++) {
            final List<String> sub = b == 0 ? all.subList(0, mid) : all.subList(mid, all.size());
            if (sub.isEmpty()) continue;
            if (!canUseProvider(spec, summary.estimatedTokens, 4000, false, runReqs[0])) break;
            final String prompt = IosgramWrappedNarrative.PromptBuilder.userPromptSubset(summary, sub, b == 0);
            final String raw = callProvider(spec, sysPrompt, prompt, 16384, runReqs, diagOut, null);
            final IosgramWrappedNarrative.WrappedNarrativeV1 part =
                raw != null ? IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(raw) : null;
            if (part != null) {
                if (b == 0) {
                    mergeExtras(merged, part, true);
                } else {
                    mergeExtras(merged, part, false);
                }
                for (IosgramWrappedNarrative.CardNarrative c : part.cards) replaceOrAddCard(merged, c);
            }
        }
        return merged;
    }

    private static IosgramWrappedNarrative.WrappedNarrativeV1 runBatched(
            IosgramWrappedCore.ProviderSpec spec, String sysPrompt,
            IosgramWrappedCore.WrappedSummaryV1 summary, boolean ru,
            AtomicBoolean cancelled, int[] runReqs, StatusCallback cb, StringBuilder diagOut) {
        final List<String> all = summary.eligibleCards;
        final int chunk = Math.max(4, (all.size() + 2) / 3);
        final IosgramWrappedNarrative.WrappedNarrativeV1 merged = new IosgramWrappedNarrative.WrappedNarrativeV1();
        merged.year = summary.year;
        int batchIdx = 0;
        for (int i = 0; i < all.size() && !cancelled.get(); i += chunk) {
            if (batchIdx > 0) {
                // Respect Groq 8K TPM rolling window cleanly
                for (int sec = 65; sec > 0 && !cancelled.get(); sec--) {
                    if (cb != null && sec % 5 == 0) {
                        cb.onStatus(ru
                            ? ("Пауза бесплатного лимита (" + sec + " с)…")
                            : ("Free-tier cooldown (" + sec + "s)…"));
                    }
                    try { Thread.sleep(1000L); } catch (InterruptedException e) { return merged; }
                }
            }
            if (cancelled.get()) break;
            final List<String> sub = all.subList(i, Math.min(all.size(), i + chunk));
            final String prompt = IosgramWrappedNarrative.PromptBuilder.userPromptSubset(summary, sub, batchIdx == 0);
            final String raw = callProvider(spec, sysPrompt, prompt, 4096, runReqs, diagOut, null);
            final IosgramWrappedNarrative.WrappedNarrativeV1 part =
                raw != null ? IosgramWrappedNarrative.WrappedNarrativeV1.fromJson(raw) : null;
            if (part != null) {
                if (batchIdx == 0) {
                    mergeExtras(merged, part, true);
                } else {
                    mergeExtras(merged, part, false);
                }
                for (IosgramWrappedNarrative.CardNarrative c : part.cards) {
                    replaceOrAddCard(merged, c);
                }
            }
            batchIdx++;
        }
        return merged;
    }

    private static boolean canUseProvider(IosgramWrappedCore.ProviderSpec spec, int inTok, int outTok,
                                          boolean isRegen, int runReqs) {
        if (!IosgramWrappedSecrets.isProviderConfigured(spec.providerId)) return false;
        if (IosgramWrappedSecrets.isFrozen402(spec.providerId)) return false;
        if (IosgramWrappedSecrets.getCooldownRemainingMs(spec.providerId) > 0L) return false;
        if (!IosgramWrappedCore.FreeTierGuard.isWithinQuota(runReqs, IosgramWrappedSecrets.getDailyRequestsUsed(), isRegen)) {
            return false;
        }
        if (IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE.equals(spec.providerId)) {
            final int est = IosgramWrappedCore.FreeTierGuard.estimateCloudflareNeurons(spec.modelId, inTok + 600, outTok);
            if (IosgramWrappedSecrets.getCloudflareNeuronsUsed() + est > IosgramWrappedCore.CF_NEURON_SOFT_CAP) {
                return false;
            }
        }
        return true;
    }

    private static String callProvider(IosgramWrappedCore.ProviderSpec spec, String sysPrompt,
                                       String userPrompt, int maxOutTokens, int[] runReqs,
                                       StringBuilder diagOut, String[] finishReasonOut) {
        return callProvider(spec, sysPrompt, userPrompt, maxOutTokens, READ_TIMEOUT_MS, runReqs, diagOut, finishReasonOut);
    }

    private static String callProvider(IosgramWrappedCore.ProviderSpec spec, String sysPrompt,
                                       String userPrompt, int maxOutTokens, int readTimeoutMs, int[] runReqs,
                                       StringBuilder diagOut, String[] finishReasonOut) {
        final String p = spec.providerId;
        String url = spec.endpointUrl;
        final Map<String, String> headers = new HashMap<>();
        final String bodyJson;

        if (IosgramWrappedCore.FreeTierGuard.P_GEMINI.equals(p)) {
            final String key = IosgramWrappedSecrets.getGeminiKey();
            headers.put("x-goog-api-key", key);
            final Map<String, Object> root = new LinkedHashMap<>();
            final Map<String, Object> sys = new LinkedHashMap<>();
            sys.put("parts", Collections.singletonList(Collections.singletonMap("text", sysPrompt)));
            root.put("system_instruction", sys);
            final Map<String, Object> msg = new LinkedHashMap<>();
            msg.put("role", "user");
            msg.put("parts", Collections.singletonList(Collections.singletonMap("text", userPrompt)));
            root.put("contents", Collections.singletonList(msg));
            final Map<String, Object> cfg = new LinkedHashMap<>();
            cfg.put("responseMimeType", "application/json");
            cfg.put("maxOutputTokens", maxOutTokens);
            cfg.put("temperature", 0.72);
            // Gemini 3.x / 4 require thinkingLevel (legacy budget parameter is deprecated and may fail).
            // gemini-3.8-flash rejects "minimal" — use "low"; flash-lite supports "minimal".
            final String mid = spec.modelId != null ? spec.modelId : "";
            if (mid.startsWith("gemini-3") || mid.startsWith("gemini-4")) {
                final String lvl = mid.contains("flash-lite") ? "minimal" : "low";
                cfg.put("thinkingConfig", Collections.singletonMap("thinkingLevel", lvl));
            }
            root.put("generationConfig", cfg);
            bodyJson = IosgramWrappedCore.MiniJson.stringify(root);
            if (!IosgramWrappedCore.FreeTierGuard.isGeminiBodySafe(bodyJson)) {
                appendDiag(diagOut, "blocked_by_body_guard");
                return null;
            }
        } else if (IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE.equals(p)) {
            url = IosgramWrappedCore.FreeTierGuard.buildCloudflareUrl(
                IosgramWrappedSecrets.getCloudflareAccountId(), spec.modelId);
            headers.put("Authorization", "Bearer " + IosgramWrappedSecrets.getCloudflareToken());
            final Map<String, Object> root = new LinkedHashMap<>();
            root.put("messages", Arrays.asList(
                chatMsg("system", sysPrompt),
                chatMsg("user", userPrompt)
            ));
            root.put("max_tokens", maxOutTokens);
            root.put("temperature", 0.7);
            bodyJson = IosgramWrappedCore.MiniJson.stringify(root);
        } else {
            // OpenAI-compatible: Z.AI, OpenRouter, Groq
            final String key;
            if (IosgramWrappedCore.FreeTierGuard.P_ZAI.equals(p)) {
                key = IosgramWrappedSecrets.getZaiKey();
            } else if (IosgramWrappedCore.FreeTierGuard.P_OPENROUTER.equals(p)) {
                key = IosgramWrappedSecrets.getOpenRouterKey();
                if (!checkOpenRouterQuota(key)) return null;
                headers.put("HTTP-Referer", "https://github.com/iosgram-personal");
                headers.put("X-Title", "iOSgram Wrapped");
            } else {
                key = IosgramWrappedSecrets.getGroqKey();
            }
            headers.put("Authorization", "Bearer " + key);
            final Map<String, Object> root = new LinkedHashMap<>();
            root.put("model", spec.modelId);
            root.put("messages", Arrays.asList(
                chatMsg("system", sysPrompt),
                chatMsg("user", userPrompt)
            ));
            root.put("max_tokens", maxOutTokens);
            root.put("temperature", 0.72);
            root.put("response_format", Collections.singletonMap("type", "json_object"));
            if (IosgramWrappedCore.FreeTierGuard.P_ZAI.equals(p)) {
                root.put("thinking", Collections.singletonMap("type", "disabled"));
            }
            if (IosgramWrappedCore.FreeTierGuard.P_OPENROUTER.equals(p)) {
                final List<String> fallbacks = Arrays.asList(spec.modelId, "openrouter/free");
                if (!IosgramWrappedCore.FreeTierGuard.areOpenRouterModelsFree(fallbacks)) return null;
                root.put("models", fallbacks);
            }
            bodyJson = IosgramWrappedCore.MiniJson.stringify(root);
        }

        // Final hard compile-time allowlist guard
        if (!IosgramWrappedCore.FreeTierGuard.isAllowed(p, url, spec.modelId)) {
            return null;
        }

        runReqs[0]++;
        IosgramWrappedSecrets.incrementDailyRequests();

        final IosgramHttp.HttpResult res;
        if (IosgramWrappedCore.FreeTierGuard.P_ZAI.equals(p)) {
            synchronized (ZAI_LOCK) {
                res = IosgramHttp.postJson(
                    url, headers, bodyJson, CONNECT_TIMEOUT_MS, readTimeoutMs, MAX_RESP_BYTES);
            }
        } else {
            res = IosgramHttp.postJson(
                url, headers, bodyJson, CONNECT_TIMEOUT_MS, readTimeoutMs, MAX_RESP_BYTES);
        }

        if (res.code == 402) {
            IosgramWrappedSecrets.markFrozen402(p);
            appendDiag(diagOut, "HTTP 402 (frozen)");
            return null;
        }
        if (res.code == 429) {
            final long waitMs = parseRetryAfterMs(res.header("retry-after"));
            IosgramWrappedSecrets.setCooldownMs(p, waitMs);
            appendDiag(diagOut, "HTTP 429 (rate limit " + (waitMs / 1000L) + "s)");
            return null;
        }
        if (!res.isOk() || res.body.isEmpty()) {
            final String errMsg = extractErrorSnippet(res);
            appendDiag(diagOut, "HTTP " + res.code + (errMsg.isEmpty() ? "" : (" " + errMsg)));
            if (res.code == 403 || res.code == 401) {
                IosgramWrappedSecrets.setCooldownMs(p, 15 * 60_000L);
            } else if (res.code == 400 && errMsg.toLowerCase(java.util.Locale.US).contains("location is not supported")) {
                IosgramWrappedSecrets.setCooldownMs(p, 5 * 60_000L);
            }
            return null;
        }

        if (IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE.equals(p)) {
            final int inTok = IosgramWrappedCore.FreeTierGuard.estimateTokens(sysPrompt + userPrompt);
            final int outTok = IosgramWrappedCore.FreeTierGuard.estimateTokens(res.body);
            IosgramWrappedSecrets.addCloudflareNeurons(
                IosgramWrappedCore.FreeTierGuard.estimateCloudflareNeurons(spec.modelId, inTok, outTok));
        }

        final String extracted = extractAssistantContent(p, res.body, finishReasonOut);
        if (extracted == null) {
            appendDiag(diagOut, "HTTP 200 empty_content"
                + (finishReasonOut != null && finishReasonOut[0] != null ? (" finish=" + finishReasonOut[0]) : ""));
        }
        return extracted;
    }

    private static boolean checkOpenRouterQuota(String key) {
        final Map<String, String> hdrs = new HashMap<>();
        hdrs.put("Authorization", "Bearer " + key);
        final IosgramHttp.HttpResult r = IosgramHttp.getWithHeaders(
            IosgramWrappedCore.FreeTierGuard.URL_OPENROUTER_KEY, hdrs, 8_000, 32 * 1024);
        if (!r.isOk()) return true; // Proceed and let main endpoint judge if offline/transient
        final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(r.body));
        final Map<String, Object> data = root != null ? IosgramWrappedCore.MiniJson.asMap(root.get("data")) : null;
        if (data == null) return true;
        final int used = IosgramWrappedCore.MiniJson.numInt(data, "free_model_daily_requests", -1);
        if (used >= 48) {
            IosgramWrappedSecrets.setCooldownMs(IosgramWrappedCore.FreeTierGuard.P_OPENROUTER, 3600_000L);
            return false;
        }
        return true;
    }

    private static String extractAssistantContent(String providerId, String body, String[] finishReasonOut) {
        final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(body));
        if (root == null) return null;
        if (IosgramWrappedCore.FreeTierGuard.P_GEMINI.equals(providerId)) {
            final List<Object> cands = IosgramWrappedCore.MiniJson.asList(root.get("candidates"));
            if (cands == null || cands.isEmpty()) return null;
            final Map<String, Object> c0 = IosgramWrappedCore.MiniJson.asMap(cands.get(0));
            if (c0 != null && finishReasonOut != null && finishReasonOut.length > 0) {
                finishReasonOut[0] = IosgramWrappedCore.MiniJson.str(c0, "finishReason", null);
            }
            final Map<String, Object> content = c0 != null ? IosgramWrappedCore.MiniJson.asMap(c0.get("content")) : null;
            final List<Object> parts = content != null ? IosgramWrappedCore.MiniJson.asList(content.get("parts")) : null;
            if (parts == null || parts.isEmpty()) return null;
            final StringBuilder nonThought = new StringBuilder();
            String lastJsonLike = null;
            for (Object po : parts) {
                final Map<String, Object> pm = IosgramWrappedCore.MiniJson.asMap(po);
                if (pm == null) continue;
                // Skip Gemini 3/4 internal thinking parts so we never parse reasoning text as JSON
                if (Boolean.TRUE.equals(pm.get("thought"))) continue;
                final String t = IosgramWrappedCore.MiniJson.str(pm, "text", "");
                final String tr = t.trim();
                if (!tr.isEmpty()) {
                    if (nonThought.length() > 0) nonThought.append('\n');
                    nonThought.append(tr);
                    if (tr.indexOf('{') >= 0) lastJsonLike = tr;
                }
            }
            if (lastJsonLike != null && nonThought.length() == lastJsonLike.length()) return lastJsonLike;
            if (nonThought.length() > 0) return nonThought.toString();
            // Fallback only if every part was flagged thought
            for (int i = parts.size() - 1; i >= 0; i--) {
                final Map<String, Object> pm = IosgramWrappedCore.MiniJson.asMap(parts.get(i));
                final String t = IosgramWrappedCore.MiniJson.str(pm, "text", "").trim();
                if (t.indexOf('{') >= 0) return t;
            }
            return null;
        }
        if (IosgramWrappedCore.FreeTierGuard.P_CLOUDFLARE.equals(providerId)) {
            final Map<String, Object> result = IosgramWrappedCore.MiniJson.asMap(root.get("result"));
            if (result != null) {
                final String direct = IosgramWrappedCore.MiniJson.str(result, "response", "");
                if (!direct.trim().isEmpty()) return direct;
                final List<Object> choices = IosgramWrappedCore.MiniJson.asList(result.get("choices"));
                if (choices != null && !choices.isEmpty()) {
                    return readChoiceContent(choices.get(0));
                }
            }
            return null;
        }
        final List<Object> choices = IosgramWrappedCore.MiniJson.asList(root.get("choices"));
        if (choices == null || choices.isEmpty()) return null;
        final Map<String, Object> ch0 = IosgramWrappedCore.MiniJson.asMap(choices.get(0));
        if (ch0 != null && finishReasonOut != null && finishReasonOut.length > 0) {
            finishReasonOut[0] = IosgramWrappedCore.MiniJson.str(ch0, "finish_reason", null);
        }
        return readChoiceContent(choices.get(0));
    }

    private static String readChoiceContent(Object choiceObj) {
        final Map<String, Object> ch = IosgramWrappedCore.MiniJson.asMap(choiceObj);
        final Map<String, Object> msg = ch != null ? IosgramWrappedCore.MiniJson.asMap(ch.get("message")) : null;
        return IosgramWrappedCore.MiniJson.str(msg, "content", null);
    }

    private static Map<String, Object> chatMsg(String role, String content) {
        final Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

    private static long parseRetryAfterMs(String header) {
        if (TextUtils.isEmpty(header)) return 90_000L;
        try {
            final long sec = Long.parseLong(header.trim());
            return Math.max(10_000L, Math.min(24L * 3600_000L, sec * 1000L));
        } catch (NumberFormatException ignore) {
            return 120_000L;
        }
    }

    private static void mergeExtras(IosgramWrappedNarrative.WrappedNarrativeV1 dst,
                                    IosgramWrappedNarrative.WrappedNarrativeV1 src,
                                    boolean overwrite) {
        if (dst == null || src == null) return;
        if (overwrite || "n".equals(dst.detectedGender)) {
            if (!"n".equals(src.detectedGender)) dst.detectedGender = src.detectedGender;
        }
        if ((overwrite || TextUtils.isEmpty(dst.coverTitle)) && !TextUtils.isEmpty(src.coverTitle)) dst.coverTitle = src.coverTitle;
        if ((overwrite || TextUtils.isEmpty(dst.coverSubtitle)) && !TextUtils.isEmpty(src.coverSubtitle)) dst.coverSubtitle = src.coverSubtitle;
        if ((overwrite || TextUtils.isEmpty(dst.coverTagline)) && !TextUtils.isEmpty(src.coverTagline)) dst.coverTagline = src.coverTagline;
        if ((overwrite || dst.coverHighlights.isEmpty()) && !src.coverHighlights.isEmpty()) {
            dst.coverHighlights.clear();
            dst.coverHighlights.addAll(src.coverHighlights);
        }
        if ((overwrite || dst.coverMoodWords.isEmpty()) && !src.coverMoodWords.isEmpty()) {
            dst.coverMoodWords.clear();
            dst.coverMoodWords.addAll(src.coverMoodWords);
        }
        if ((overwrite || TextUtils.isEmpty(dst.posterQuote)) && !TextUtils.isEmpty(src.posterQuote)) dst.posterQuote = src.posterQuote;
        if ((overwrite || TextUtils.isEmpty(dst.posterHeadline)) && !TextUtils.isEmpty(src.posterHeadline)) dst.posterHeadline = src.posterHeadline;
        if ((overwrite || TextUtils.isEmpty(dst.posterOutro)) && !TextUtils.isEmpty(src.posterOutro)) dst.posterOutro = src.posterOutro;
        if ((overwrite || TextUtils.isEmpty(dst.compatTitle)) && !TextUtils.isEmpty(src.compatTitle)) dst.compatTitle = src.compatTitle;
        if ((overwrite || TextUtils.isEmpty(dst.compatSubtitle)) && !TextUtils.isEmpty(src.compatSubtitle)) dst.compatSubtitle = src.compatSubtitle;
        if (!src.compatVerdicts.isEmpty()) {
            if (overwrite) dst.compatVerdicts.clear();
            for (Map.Entry<String, String> e : src.compatVerdicts.entrySet()) {
                if (overwrite || !dst.compatVerdicts.containsKey(e.getKey())) {
                    dst.compatVerdicts.put(e.getKey(), e.getValue());
                }
            }
        }
        if ((overwrite || dst.quiz.isEmpty()) && !src.quiz.isEmpty()) {
            dst.quiz.clear();
            dst.quiz.addAll(src.quiz);
        }
        if ((overwrite || dst.quizVerdicts.isEmpty()) && !src.quizVerdicts.isEmpty()) {
            dst.quizVerdicts.clear();
            dst.quizVerdicts.addAll(src.quizVerdicts);
        }
        if ((overwrite || dst.topQuotes.isEmpty()) && !src.topQuotes.isEmpty()) {
            dst.topQuotes.clear();
            dst.topQuotes.addAll(src.topQuotes);
        }
    }

    private static void replaceOrAddCard(IosgramWrappedNarrative.WrappedNarrativeV1 n,
                                         IosgramWrappedNarrative.CardNarrative card) {
        for (int i = 0; i < n.cards.size(); i++) {
            if (n.cards.get(i).id.equals(card.id)) {
                n.cards.set(i, card);
                return;
            }
        }
        n.cards.add(card);
    }

    private static void reorderCards(IosgramWrappedNarrative.WrappedNarrativeV1 n, List<String> order) {
        final List<IosgramWrappedNarrative.CardNarrative> sorted = new ArrayList<>();
        for (String id : order) {
            final IosgramWrappedNarrative.CardNarrative c = n.findCard(id);
            if (c != null) sorted.add(c);
        }
        for (IosgramWrappedNarrative.CardNarrative c : n.cards) {
            if (!sorted.contains(c)) sorted.add(c);
        }
        n.cards.clear();
        n.cards.addAll(sorted);
    }

    private static void appendDiag(StringBuilder sb, String entry) {
        if (sb == null || TextUtils.isEmpty(entry)) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append(entry);
    }

    private static String extractErrorSnippet(IosgramHttp.HttpResult res) {
        if (res == null) return "";
        if (!TextUtils.isEmpty(res.error)) return "(" + clipErr(res.error) + ")";
        if (TextUtils.isEmpty(res.body)) return "";
        try {
            final Map<String, Object> root = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(res.body));
            if (root != null) {
                final Map<String, Object> err = IosgramWrappedCore.MiniJson.asMap(root.get("error"));
                if (err != null) {
                    final String m = IosgramWrappedCore.MiniJson.str(err, "message", "");
                    if (!m.isEmpty()) return "(" + clipErr(m) + ")";
                }
                final String detail = IosgramWrappedCore.MiniJson.str(root, "detail",
                    IosgramWrappedCore.MiniJson.str(root, "message", ""));
                if (!detail.isEmpty()) return "(" + clipErr(detail) + ")";
            }
        } catch (Throwable ignore) {}
        return "(" + clipErr(res.body) + ")";
    }

    private static String clipErr(String s) {
        final String clean = s.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
        return clean.length() > 96 ? clean.substring(0, 96) + "…" : clean;
    }

    public static String friendlySourceLabel(String sourceMode, boolean ru) {
        if (sourceMode != null && sourceMode.startsWith("ai_")) {
            final String model = IosgramWrappedSecrets.getLastAiModel();
            if (!TextUtils.isEmpty(model)) {
                return (ru ? "ИИ-анализ: " : "AI analysis: ") + model;
            }
            return ru ? "Смысловой анализ" : "AI analysis";
        }
        return ru ? "Собрано локально на устройстве" : "Generated locally on device";
    }

    // ---- Phase 29: compact, on-demand, cached AI TL;DR for Period Summary & Chat Stats --------

    private static final String TLDR_PREFS = "iosgram_ai_tldr_cache_v1";
    private static final long TLDR_TTL_MS = 7L * 24L * 3600L * 1000L;
    private static final int TLDR_MAX_ENTRIES = 40;

    public static final class TldrResult {
        public final String headline;
        public final String summary;
        public final List<String> points;
        public final String providerId;
        public final String modelId;
        public final boolean ok;
        public final String error;
        public final long createdAtMs;

        public TldrResult(String headline, String summary, List<String> points,
                          String providerId, String modelId, boolean ok, String error, long createdAtMs) {
            this.headline = headline != null ? headline : "";
            this.summary = summary != null ? summary : "";
            this.points = points != null ? points : Collections.emptyList();
            this.providerId = providerId != null ? providerId : "";
            this.modelId = modelId != null ? modelId : "";
            this.ok = ok;
            this.error = error != null ? error : "";
            this.createdAtMs = createdAtMs;
        }

        public static TldrResult fail(String error) {
            return new TldrResult("", "", Collections.emptyList(), "", "", false, error, 0L);
        }
    }

    private static SharedPreferences tldrPrefs() {
        final Context ctx = ApplicationLoader.applicationContext;
        return ctx != null ? ctx.getSharedPreferences(TLDR_PREFS, Context.MODE_PRIVATE) : null;
    }

    public static TldrResult loadCachedTldr(String cacheKey) {
        if (TextUtils.isEmpty(cacheKey)) return null;
        final SharedPreferences sp = tldrPrefs();
        if (sp == null) return null;
        final String raw = sp.getString(cacheKey, null);
        if (TextUtils.isEmpty(raw)) return null;
        try {
            final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(raw));
            if (m == null) return null;
            final long ts = IosgramWrappedCore.MiniJson.numLong(m, "ts", 0L);
            if (ts <= 0L || System.currentTimeMillis() - ts > TLDR_TTL_MS) {
                sp.edit().remove(cacheKey).apply();
                return null;
            }
            final String headline = IosgramWrappedCore.MiniJson.str(m, "headline", "").trim();
            final String summary = IosgramWrappedCore.MiniJson.str(m, "summary", "").trim();
            final List<String> pts = IosgramWrappedCore.MiniJson.strList(m, "points");
            final String prov = IosgramWrappedCore.MiniJson.str(m, "provider", "");
            final String model = IosgramWrappedCore.MiniJson.str(m, "model", "");
            if (summary.isEmpty() && headline.isEmpty()) return null;
            return new TldrResult(headline, summary, pts, prov, model, true, "", ts);
        } catch (Throwable ignore) {
            return null;
        }
    }

    public static void saveCachedTldr(String cacheKey, TldrResult res) {
        if (TextUtils.isEmpty(cacheKey) || res == null || !res.ok) return;
        final SharedPreferences sp = tldrPrefs();
        if (sp == null) return;
        final Map<String, Object> m = new LinkedHashMap<>();
        m.put("headline", res.headline);
        m.put("summary", res.summary);
        m.put("points", res.points);
        m.put("provider", res.providerId);
        m.put("model", res.modelId);
        m.put("ts", res.createdAtMs > 0L ? res.createdAtMs : System.currentTimeMillis());
        final SharedPreferences.Editor ed = sp.edit();
        ed.putString(cacheKey, IosgramWrappedCore.MiniJson.stringify(m));
        final Map<String, ?> all = sp.getAll();
        if (all != null && all.size() >= TLDR_MAX_ENTRIES) {
            final List<Map.Entry<String, Long>> dated = new ArrayList<>();
            for (Map.Entry<String, ?> e : all.entrySet()) {
                long ts = 0L;
                if (e.getValue() instanceof String) {
                    try {
                        final Map<String, Object> em = IosgramWrappedCore.MiniJson.asMap(
                            IosgramWrappedCore.MiniJson.parse((String) e.getValue()));
                        if (em != null) ts = IosgramWrappedCore.MiniJson.numLong(em, "ts", 0L);
                    } catch (Throwable ignore) {}
                }
                dated.add(new java.util.AbstractMap.SimpleEntry<>(e.getKey(), ts));
            }
            Collections.sort(dated, (a, b) -> Long.compare(a.getValue(), b.getValue()));
            final int drop = Math.max(1, dated.size() - TLDR_MAX_ENTRIES + 4);
            for (int i = 0; i < drop && i < dated.size(); i++) {
                final String k = dated.get(i).getKey();
                if (!cacheKey.equals(k)) ed.remove(k);
            }
        }
        ed.apply();
    }

    public static void clearTldrCache() {
        final SharedPreferences sp = tldrPrefs();
        if (sp != null) sp.edit().clear().apply();
    }

    public static String applyTokens(String text, Map<String, String> tokenToName) {
        if (TextUtils.isEmpty(text) || tokenToName == null || tokenToName.isEmpty()) return text != null ? text : "";
        String out = text;
        for (Map.Entry<String, String> e : tokenToName.entrySet()) {
            if (!TextUtils.isEmpty(e.getKey()) && e.getValue() != null) {
                out = out.replace(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    /**
     * Generates a very low-token JSON TL;DR via the shared free-tier provider chain.
     * Callers must supply already-anonymized, compact numeric payloads (typically 180–320 tokens)
     * and invoke only on explicit user action.
     */
    public static TldrResult generateCompactTldr(String cacheKey, String sysPrompt,
                                                 String compactDataJson, boolean ru,
                                                 boolean forceRefresh, AtomicBoolean cancelled) {
        return generateCompactTldr(cacheKey, sysPrompt, compactDataJson, ru, forceRefresh, cancelled, true);
    }

    /**
     * Variant allowing callers that resolve {@code {{p1}}}/{@code {{g1}}} tokens post-hoc to skip
     * writing raw unresolved tokens into SharedPreferences, saving one cache slot per summary.
     */
    public static TldrResult generateCompactTldr(String cacheKey, String sysPrompt,
                                                 String compactDataJson, boolean ru,
                                                 boolean forceRefresh, AtomicBoolean cancelled,
                                                 boolean cacheResult) {
        if (!forceRefresh && cacheResult) {
            final TldrResult cached = loadCachedTldr(cacheKey);
            if (cached != null) return cached;
        }
        if (!IosgramWrappedSecrets.isAiEnabled() || !IosgramWrappedSecrets.hasAnyLlmKey()) {
            return TldrResult.fail(ru ? "ИИ не настроен" : "AI is not configured");
        }
        // Prefer flash-lite first for tiny TL;DR calls (supports minimal thinking & uses fewest tokens),
        // falling back across the full DEFAULT_CHAIN in order.
        final List<IosgramWrappedCore.ProviderSpec> order = new ArrayList<>();
        for (IosgramWrappedCore.ProviderSpec s : IosgramWrappedCore.FreeTierGuard.DEFAULT_CHAIN) {
            if (s.modelId != null && s.modelId.contains("flash-lite")) order.add(s);
        }
        for (IosgramWrappedCore.ProviderSpec s : IosgramWrappedCore.FreeTierGuard.DEFAULT_CHAIN) {
            if (!order.contains(s)) order.add(s);
        }

        final String safeData = compactDataJson != null && compactDataJson.length() > 2600
            ? compactDataJson.substring(0, 2600) : (compactDataJson != null ? compactDataJson : "{}");
        final int estIn = IosgramWrappedCore.FreeTierGuard.estimateTokens(sysPrompt + safeData);
        final int[] runReqs = new int[1];
        final StringBuilder diag = new StringBuilder();

        for (IosgramWrappedCore.ProviderSpec spec : order) {
            if (cancelled != null && cancelled.get()) {
                return TldrResult.fail(ru ? "Отменено" : "Cancelled");
            }
            final String mid = spec.modelId != null ? spec.modelId : "";
            final boolean isGemini3Plus = IosgramWrappedCore.FreeTierGuard.P_GEMINI.equals(spec.providerId)
                && (mid.startsWith("gemini-3") || mid.startsWith("gemini-4"));
            final int outBudget = (isGemini3Plus && !mid.contains("flash-lite")) ? 700 : 380;
            if (!canUseProvider(spec, estIn, outBudget, false, runReqs[0])) continue;
            final String raw = callProvider(spec, sysPrompt, safeData, outBudget, TLDR_READ_TIMEOUT_MS, runReqs, diag, null);
            final TldrResult parsed = parseTldrJson(raw, spec.providerId, mid);
            if (parsed != null && parsed.ok) {
                if (cacheResult) saveCachedTldr(cacheKey, parsed);
                return parsed;
            }
        }
        final String tail = diag.length() > 0 ? (" (" + clipErr(diag.toString()) + ")") : "";
        return TldrResult.fail((ru ? "Не удалось получить ответ ИИ" : "Could not reach AI") + tail);
    }

    private static String stripDotSeparators(String s) {
        if (s == null) return "";
        return s.replace(" \u00b7 ", ", ").replace(" \u2022 ", ", ")
            .replace('\u2022', '—').replace('\u00b7', ',').trim();
    }

    private static TldrResult parseTldrJson(String raw, String providerId, String modelId) {
        if (TextUtils.isEmpty(raw)) return null;
        try {
            final String cleaned = IosgramWrappedCore.MiniJson.stripCodeFences(raw);
            final int s = cleaned.indexOf('{');
            final int e = cleaned.lastIndexOf('}');
            final String slice = (s >= 0 && e > s) ? cleaned.substring(s, e + 1) : cleaned;
            final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(slice));
            if (m == null) return null;
            String headline = stripDotSeparators(IosgramWrappedCore.MiniJson.str(m, "headline", ""));
            String summary = stripDotSeparators(IosgramWrappedCore.MiniJson.str(m, "summary", ""));
            if (summary.isEmpty()) summary = stripDotSeparators(IosgramWrappedCore.MiniJson.str(m, "tldr", ""));
            final List<String> rawPts = IosgramWrappedCore.MiniJson.strListOrdered(m, "points");
            final List<String> pts = new ArrayList<>();
            for (String p : rawPts) {
                if (p == null) continue;
                final String cp = stripDotSeparators(p);
                if (!cp.isEmpty() && pts.size() < 3) {
                    pts.add(cp.length() > 140 ? cp.substring(0, 140).trim() + "…" : cp);
                }
            }
            if (summary.isEmpty() && headline.isEmpty()) return null;
            if (headline.length() > 96) headline = headline.substring(0, 96).trim() + "…";
            if (summary.length() > 460) summary = summary.substring(0, 460).trim() + "…";
            return new TldrResult(headline, summary, pts, providerId, modelId, true, "", System.currentTimeMillis());
        } catch (Throwable ignore) {
            return null;
        }
    }
}
