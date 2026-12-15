package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java narrative contract ({@code wrapped_narrative_v1}), strict grounded-evidence validator,
 * prompt builder (1-shot, batched, repair, single-card regen), and rich deterministic local fallback
 * engine used whenever no free cloud API key is configured or all free providers are exhausted.
 */
public final class IosgramWrappedNarrative {

    public static final Set<String> VALID_LAYOUTS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "HERO_STRIP", "ASYM_MASONRY", "COLLAGE_FLOAT", "EDITORIAL_SPLIT", "QUAD_GRID"
    )));

    public static final Set<String> VALID_SCENES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "HERO_FOREST", "AIRY_CLOUDS", "FROST_CANVAS", "AURORA_NIGHT", "LIGHT_FESTIVE"
    )));

    public static final Set<String> VALID_CONFIDENCE = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "high", "medium", "low"
    )));

    public static final Set<String> VALID_ASPECTS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "portrait", "square", "landscape"
    )));

    private static final Pattern HEX_RE = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Pattern NUM_RE = Pattern.compile("\\b(\\d{2,6})\\b");
    private static final Pattern PLACEHOLDER_RE = Pattern.compile("\\{\\{(p\\d+)\\}\\}");

    private static final Set<Long> ALLOWED_COMMON_NUMS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        10L, 12L, 14L, 15L, 16L, 20L, 24L, 25L, 30L, 35L, 45L, 50L, 52L, 60L, 70L, 80L, 90L, 95L,
        100L, 180L, 200L, 365L, 366L, 1980L, 1990L, 1995L, 1998L, 1999L, 2000L, 2004L, 2005L,
        2006L, 2007L, 2008L, 2009L, 2010L, 2012L, 2014L, 2015L, 2016L, 2018L, 2020L, 2024L, 2025L, 2026L, 2027L
    )));

    private IosgramWrappedNarrative() {
    }

    // ---- Models -------------------------------------------------------------------------------

    public static final class CandidateScore {
        public String label = "";
        public int score;

        public CandidateScore() {}

        public CandidateScore(String label, int score) {
            this.label = label;
            this.score = score;
        }
    }

    public static final class CompositionSpec {
        public String layout = "ASYM_MASONRY";
        public String scene = "AIRY_CLOUDS";
        public int imageCount = 3;
        public final List<String> aspects = new ArrayList<>();
    }

    public static final class CardNarrative {
        public String id = "";
        public String eyebrow = "";
        public String title = "";
        public String subtitle = "";
        public String body = "";
        public String accentHex = "#82C6FF";
        public String confidence = "medium";
        public final List<String> palette = new ArrayList<>();
        public final List<String> takeaways = new ArrayList<>();
        public final List<String> moodTags = new ArrayList<>();
        public final List<String> evidenceIds = new ArrayList<>();
        public final List<CandidateScore> candidates = new ArrayList<>();
        public final List<String> imageQueries = new ArrayList<>();
        public final CompositionSpec composition = new CompositionSpec();

        public Map<String, Object> toMap() {
            final Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("eyebrow", eyebrow);
            m.put("title", title);
            m.put("subtitle", subtitle);
            m.put("body", body);
            m.put("accent_hex", accentHex);
            m.put("confidence", confidence);
            m.put("palette", palette);
            m.put("takeaways", takeaways);
            m.put("mood_tags", moodTags);
            m.put("evidence_ids", evidenceIds);
            final List<Object> cl = new ArrayList<>();
            for (CandidateScore cs : candidates) {
                final Map<String, Object> cm = new LinkedHashMap<>();
                cm.put("label", cs.label);
                cm.put("score", cs.score);
                cl.add(cm);
            }
            m.put("candidates", cl);
            m.put("image_queries", imageQueries);
            final Map<String, Object> comp = new LinkedHashMap<>();
            comp.put("layout", composition.layout);
            comp.put("scene", composition.scene);
            comp.put("image_count", composition.imageCount);
            comp.put("aspects", composition.aspects);
            m.put("composition", comp);
            return m;
        }

        public static CardNarrative fromMap(Map<String, Object> m) {
            if (m == null) return null;
            final CardNarrative c = new CardNarrative();
            c.id = cleanBullet(IosgramWrappedCore.MiniJson.str(m, "id", "")).trim();
            if (c.id.isEmpty()) return null;
            c.eyebrow = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(m, "eyebrow", "")), 40);
            c.title = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(m, "title", "")), 72);
            c.subtitle = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(m, "subtitle", "")), 140);
            c.body = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(m, "body", "")), 420);
            c.accentHex = sanitizeHex(IosgramWrappedCore.MiniJson.str(m, "accent_hex", ""), "#82C6FF");
            final String conf = IosgramWrappedCore.MiniJson.str(m, "confidence", "medium").toLowerCase(Locale.US);
            c.confidence = VALID_CONFIDENCE.contains(conf) ? conf : "medium";
            for (String h : IosgramWrappedCore.MiniJson.strList(m, "palette")) {
                if (HEX_RE.matcher(h).matches() && c.palette.size() < 5) c.palette.add(h.toUpperCase(Locale.US));
            }
            if (c.palette.isEmpty()) {
                c.palette.addAll(Arrays.asList(c.accentHex, "#1F2E42", "#D8E4F0", "#F3CA7E"));
            }
            for (String t : IosgramWrappedCore.MiniJson.strList(m, "takeaways")) {
                if (c.takeaways.size() < 4) c.takeaways.add(clip(cleanBullet(t), 120));
            }
            for (String t : IosgramWrappedCore.MiniJson.strList(m, "mood_tags")) {
                if (c.moodTags.size() < 5) c.moodTags.add(clip(cleanBullet(t), 28));
            }
            c.evidenceIds.addAll(IosgramWrappedCore.MiniJson.strList(m, "evidence_ids"));
            final List<Object> rawCand = IosgramWrappedCore.MiniJson.asList(m.get("candidates"));
            if (rawCand != null) {
                for (Object o : rawCand) {
                    final Map<String, Object> cm = IosgramWrappedCore.MiniJson.asMap(o);
                    if (cm != null && c.candidates.size() < 4) {
                        final String lbl = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(cm, "label", "")), 42);
                        final int sc = Math.max(1, Math.min(100, IosgramWrappedCore.MiniJson.numInt(cm, "score", 50)));
                        if (!lbl.isEmpty()) c.candidates.add(new CandidateScore(lbl, sc));
                    }
                }
            }
            for (String q : IosgramWrappedCore.MiniJson.strList(m, "image_queries")) {
                if (c.imageQueries.size() < 4 && q.length() >= 4) c.imageQueries.add(clip(q, 90));
            }
            final Map<String, Object> comp = IosgramWrappedCore.MiniJson.asMap(m.get("composition"));
            if (comp != null) {
                final String lay = IosgramWrappedCore.MiniJson.str(comp, "layout", "ASYM_MASONRY");
                c.composition.layout = VALID_LAYOUTS.contains(lay) ? lay : "ASYM_MASONRY";
                final String scn = IosgramWrappedCore.MiniJson.str(comp, "scene", "AIRY_CLOUDS");
                c.composition.scene = VALID_SCENES.contains(scn) ? scn : "AIRY_CLOUDS";
                c.composition.imageCount = Math.max(0, Math.min(4, IosgramWrappedCore.MiniJson.numInt(comp, "image_count", 3)));
                for (String a : IosgramWrappedCore.MiniJson.strList(comp, "aspects")) {
                    c.composition.aspects.add(VALID_ASPECTS.contains(a) ? a : "square");
                }
            }
            while (c.composition.aspects.size() < c.composition.imageCount) {
                c.composition.aspects.add(c.composition.aspects.size() == 0 ? "portrait" : "square");
            }
            return c;
        }
    }

    public static final class WrappedNarrativeV1 {
        public String schema = IosgramWrappedCore.SCHEMA_NARRATIVE;
        public int year;
        public String coverTitle = "";
        public String coverSubtitle = "";
        public String posterQuote = "";
        public String sourceMode = "local"; // local | ai_gemini | ai_zai | ai_openrouter | ai_cloudflare | ai_groq
        public String modelUsed = "local-deterministic";
        public final List<CardNarrative> cards = new ArrayList<>();

        public CardNarrative findCard(String id) {
            for (CardNarrative c : cards) {
                if (c.id.equals(id)) return c;
            }
            return null;
        }

        public String toJson() {
            final Map<String, Object> m = new LinkedHashMap<>();
            m.put("schema", schema);
            m.put("year", year);
            m.put("cover_title", coverTitle);
            m.put("cover_subtitle", coverSubtitle);
            m.put("poster_quote", posterQuote);
            m.put("source_mode", sourceMode);
            m.put("model_used", modelUsed);
            final List<Object> cl = new ArrayList<>();
            for (CardNarrative c : cards) cl.add(c.toMap());
            m.put("cards", cl);
            return IosgramWrappedCore.MiniJson.stringify(m);
        }

        public static WrappedNarrativeV1 fromJson(String raw) {
            final Map<String, Object> m = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(raw));
            if (m == null) return null;
            final WrappedNarrativeV1 n = new WrappedNarrativeV1();
            n.schema = IosgramWrappedCore.MiniJson.str(m, "schema", IosgramWrappedCore.SCHEMA_NARRATIVE);
            n.year = IosgramWrappedCore.MiniJson.numInt(m, "year", 0);
            n.coverTitle = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(m, "cover_title", "")), 64);
            n.coverSubtitle = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(m, "cover_subtitle", "")), 140);
            n.posterQuote = clip(cleanBullet(IosgramWrappedCore.MiniJson.str(m, "poster_quote", "")), 140);
            n.sourceMode = IosgramWrappedCore.MiniJson.str(m, "source_mode", "local");
            n.modelUsed = IosgramWrappedCore.MiniJson.str(m, "model_used", "local-deterministic");
            final List<Object> cl = IosgramWrappedCore.MiniJson.asList(m.get("cards"));
            if (cl != null) {
                for (Object o : cl) {
                    final CardNarrative cn = CardNarrative.fromMap(IosgramWrappedCore.MiniJson.asMap(o));
                    if (cn != null && !cn.title.isEmpty()) n.cards.add(cn);
                }
            }
            return n;
        }
    }

    // ---- Validation ---------------------------------------------------------------------------

    public static final class ValidationReport {
        public final List<String> invalidCardIds = new ArrayList<>();
        public final List<String> repairCardIds = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();

        public boolean isClean() {
            return invalidCardIds.isEmpty() && repairCardIds.isEmpty();
        }
    }

    public static final class NarrativeValidator {
        private NarrativeValidator() {}

        /**
         * Validates and sanitizes a parsed narrative against {@link IosgramWrappedCore.WrappedSummaryV1}.
         * Must run BEFORE any image search query is dispatched.
         */
        public static ValidationReport validate(WrappedNarrativeV1 narrative, IosgramWrappedCore.WrappedSummaryV1 summary) {
            final ValidationReport rep = new ValidationReport();
            if (narrative == null || summary == null) {
                rep.warnings.add("null_narrative_or_summary");
                return rep;
            }
            final Set<String> allowedEv = summary.evidence.keySet();
            final Set<String> allowedPeers = summary.peerById.keySet();

            final List<CardNarrative> kept = new ArrayList<>();
            final Set<String> seenIds = new HashSet<>();
            for (CardNarrative c : narrative.cards) {
                if (c.id.isEmpty() || !seenIds.add(c.id)) continue;

                // 1. Prune unknown evidence_ids (auto-anchor to summary evidence instead of dropping valid AI copy)
                final List<String> validEv = new ArrayList<>();
                for (String eid : c.evidenceIds) {
                    if (allowedEv.contains(eid)) validEv.add(eid);
                    else rep.warnings.add(c.id + ":unknown_ev:" + eid);
                }
                c.evidenceIds.clear();
                c.evidenceIds.addAll(validEv);
                if (c.evidenceIds.isEmpty() && !summary.evidence.isEmpty()) {
                    c.evidenceIds.add(summary.evidence.keySet().iterator().next());
                    if ("high".equals(c.confidence)) c.confidence = "medium";
                    rep.warnings.add(c.id + ":auto_anchored_ev");
                }

                // 2. Check placeholders {{pK}}
                final String combined = c.title + " " + c.subtitle + " " + c.body + " " + join(c.takeaways);
                boolean badPlaceholder = false;
                final Matcher pm = PLACEHOLDER_RE.matcher(combined);
                while (pm.find()) {
                    if (!allowedPeers.contains(pm.group(1))) {
                        badPlaceholder = true;
                        rep.warnings.add(c.id + ":bad_peer:" + pm.group(1));
                    }
                }
                if (badPlaceholder) {
                    rep.repairCardIds.add(c.id);
                }

                // 3. Check outgoing_only peer phrasing
                if (c.id.startsWith("person_")) {
                    final String pid = c.id.substring("person_".length());
                    final IosgramWrappedCore.PeerSummary ps = summary.peerById.get(pid);
                    if (ps == null) {
                        rep.invalidCardIds.add(c.id);
                        continue;
                    }
                    if ("outgoing_only".equals(ps.scope)) {
                        final String low = combined.toLowerCase(Locale.ROOT);
                        if (low.contains("он писал") || low.contains("она писала") || low.contains("в ответ писал")
                                || low.contains("присылал тебе") || low.contains("присылала тебе")
                                || low.contains("he wrote") || low.contains("she wrote") || low.contains("they replied")) {
                            if (!rep.repairCardIds.contains(c.id)) rep.repairCardIds.add(c.id);
                            rep.warnings.add(c.id + ":outgoing_only_claim");
                        }
                    }
                }

                // 4. Numeric fidelity (merge grouped digits like "27 197" / "27\u00A0197", allow small 0..100 ratios & ±1 rounding)
                final String numText = (c.body + " " + join(c.takeaways))
                    .replaceAll("(\\d)[\\s\\u00A0\\u202F,](?=\\d{3}\\b)", "$1");
                final Matcher nm = NUM_RE.matcher(numText);
                int unknownNumCount = 0;
                while (nm.find()) {
                    try {
                        final long v = Long.parseLong(nm.group(1));
                        if (v > 100L && v != summary.year && !ALLOWED_COMMON_NUMS.contains(v)
                                && !summary.knownNumbers.contains(v)
                                && !summary.knownNumbers.contains(v - 1L)
                                && !summary.knownNumbers.contains(v + 1L)
                                && !isPresentInEvidence(summary, c.evidenceIds, nm.group(1))) {
                            unknownNumCount++;
                            rep.warnings.add(c.id + ":ungrounded_num:" + v);
                        }
                    } catch (NumberFormatException ignore) {}
                }
                if (unknownNumCount >= 3 && !rep.repairCardIds.contains(c.id)) {
                    rep.repairCardIds.add(c.id);
                }

                // 5. Minimum copy check
                if (c.title.trim().isEmpty() || c.body.trim().length() < 12) {
                    if (!rep.repairCardIds.contains(c.id)) rep.repairCardIds.add(c.id);
                }

                kept.add(c);
            }
            narrative.cards.clear();
            narrative.cards.addAll(kept);
            return rep;
        }

        private static boolean isPresentInEvidence(IosgramWrappedCore.WrappedSummaryV1 summary, List<String> eids, String token) {
            for (String eid : eids) {
                final String txt = summary.evidence.get(eid);
                if (txt != null && txt.contains(token)) return true;
            }
            for (String txt : summary.evidence.values()) {
                if (txt != null && txt.contains(token)) return true;
            }
            return summary.json != null && summary.json.contains(token);
        }

        private static String join(List<String> list) {
            final StringBuilder sb = new StringBuilder();
            for (String s : list) sb.append(s).append(' ');
            return sb.toString();
        }
    }

    // ---- PromptBuilder ------------------------------------------------------------------------

    public static final class PromptBuilder {
        private PromptBuilder() {}

        public static String systemPrompt(boolean ru) {
            final String lang = ru ? "Russian" : "English";
            return "You are the thoughtful, warm-ironic editorial writer for iOSgram Year in Review.\n"
                + "You receive a compact anonymized JSON summary (`wrapped_summary_v1`) with atomic evidence IDs (`ev`: e01..eN).\n"
                + "STRICT RULES:\n"
                + "1. Return ONLY valid JSON matching `wrapped_narrative_v1` (no markdown, no commentary).\n"
                + "2. Write `cover_title`, `cover_subtitle`, `poster_quote`, `eyebrow`, `title`, `subtitle`, `body`, `takeaways`, `mood_tags`, `candidates[].label` in " + lang + ".\n"
                + "3. Write `image_queries` as 2-3 specific modern ENGLISH visual scenes suitable for editorial/Pinterest photography (concrete subjects, e.g. 'silver ipod classic wired earbuds on desk photo', 'rainy night neon streetlamp puddle 35mm'). NO museum art, NO engravings, NO logos, NO coats of arms, NO stock photos, NO vague single words like 'late' or 'abstract'.\n"
                + "4. Every single card MUST include 1-4 valid `evidence_ids` present in `ev`. NEVER invent numbers, dates, facts, quotes, or songs. Format numbers without extra spaces (e.g. 27197).\n"
                + "5. Refer to contacts strictly via placeholders `{{p1}}`, `{{p2}}`, etc. If a peer has `scope: outgoing_only`, never claim what that person wrote or said. When mentioning a generalized topic, include 2-3 real matched keywords from `topic_keywords` in parentheses when available. For `day_vs_night`, if day and night share the same #1 topic, highlight the distinct topic that grows most at night. If `call_min` is 0, say brief/unanswered instead of '~0 min'.\n"
                + "6. Tone: warm, observant, lightly ironic, human, literary — like a clever close friend. NO politics, NO harsh roast, NO generic horoscope fluff, NO bullet character '•'.\n"
                + "7. Generate ONLY cards listed in `eligible_cards`. Vary `composition.layout` across `HERO_STRIP`, `ASYM_MASONRY`, `COLLAGE_FLOAT`, `EDITORIAL_SPLIT`, `QUAD_GRID` and `composition.scene` across `HERO_FOREST`, `AIRY_CLOUDS`, `FROST_CANVAS`, `AURORA_NIGHT`, `LIGHT_FESTIVE`.\n"
                + "8. Pick rich, cohesive hex `accent_hex` and 4-5 `palette` colors (#RRGGBB) matching each card's real mood (not always cyan/gold!).\n"
                + "9. JSON shape:\n"
                + "{\"schema\":\"wrapped_narrative_v1\",\"year\":2026,\"cover_title\":\"...\",\"cover_subtitle\":\"...\",\"poster_quote\":\"...\","
                + "\"cards\":[{\"id\":\"decade\",\"eyebrow\":\"...\",\"title\":\"...\",\"subtitle\":\"...\",\"body\":\"...\",\"accent_hex\":\"#82C6FF\","
                + "\"confidence\":\"high|medium|low\",\"palette\":[\"#...\",\"#...\",\"#...\",\"#...\"],\"takeaways\":[\"...\"],"
                + "\"mood_tags\":[\"...\"],\"evidence_ids\":[\"e01\"],\"candidates\":[{\"label\":\"...\",\"score\":82}],"
                + "\"image_queries\":[\"...\"],\"composition\":{\"layout\":\"ASYM_MASONRY\",\"scene\":\"AIRY_CLOUDS\",\"image_count\":3,\"aspects\":[\"portrait\",\"square\",\"landscape\"]}}]}";
        }

        public static String userPromptFull(IosgramWrappedCore.WrappedSummaryV1 summary) {
            return "Create the full `wrapped_narrative_v1` JSON for all `eligible_cards` in this summary:\n" + summary.json;
        }

        public static String userPromptSubset(IosgramWrappedCore.WrappedSummaryV1 summary, List<String> cardIds, boolean includeHeader) {
            return "Create `wrapped_narrative_v1` JSON containing ONLY these card IDs: "
                + IosgramWrappedCore.MiniJson.stringify(cardIds)
                + (includeHeader ? " (also include cover_title, cover_subtitle, poster_quote)." : ".")
                + "\nSummary:\n" + summary.json;
        }

        public static String userPromptRepair(IosgramWrappedCore.WrappedSummaryV1 summary, List<String> cardIds, List<String> warnings) {
            return "Regenerate ONLY these invalid cards: " + IosgramWrappedCore.MiniJson.stringify(cardIds)
                + "\nIssues to fix: " + IosgramWrappedCore.MiniJson.stringify(warnings)
                + "\nEnsure every number comes verbatim from `ev`, every `evidence_id` exists in `ev`, and `outgoing_only` peers are never quoted.\n"
                + "Return JSON `{\"cards\":[...]}`.\nSummary:\n" + summary.json;
        }
    }

    // ---- Deterministic Local Fallback Engine (0 API keys / offline / exhausted) ---------------

    public static final class LocalNarrativeFallback {
        private LocalNarrativeFallback() {}

        public static WrappedNarrativeV1 build(IosgramWrappedCore.SummaryInput in, IosgramWrappedCore.WrappedSummaryV1 summary) {
            final boolean ru = in.ru;
            final WrappedNarrativeV1 n = new WrappedNarrativeV1();
            n.year = in.year;
            n.sourceMode = "local";
            n.modelUsed = "local-deterministic";

            final List<Map.Entry<String, Integer>> topTopics = IosgramWrappedCore.SummaryBuilder.sortMapDesc(in.globalTopics);
            final String leadTopicId = topTopics.isEmpty() ? "" : topTopics.get(0).getKey();
            final String leadTopic = leadTopicId.isEmpty()
                ? (ru ? "живое общение" : "everyday conversations")
                : IosgramWrappedCore.SummaryBuilder.topicTitleWithKeywords(leadTopicId, in, ru);
            final String leadArtist = in.topArtists.isEmpty() ? "" : in.topArtists.get(0).label;
            final String leadGenre = in.topGenres.isEmpty() ? "" : in.topGenres.get(0).label;
            final int denom = Math.max(1, in.sentMessages);
            final int nightPct = IosgramWrappedCore.SummaryBuilder.pct(in.nightMessages, denom);

            final String era = inferDecade(in, ru);
            final String[] aes = inferAesthetic(in, ru);

            n.coverTitle = ru ? ("Твой " + in.year + "-й") : ("Your " + in.year);
            n.coverSubtitle = ru
                ? ("Год с характером " + aes[0] + " — " + in.activeDays + " активных дней и " + in.sentMessages + " сообщений")
                : ("A year shaped by " + aes[0] + " — " + in.activeDays + " active days and " + in.sentMessages + " messages");
            n.posterQuote = ru
                ? ("Эпоха: " + era + " — «" + aes[0] + "»")
                : ("Era: " + era + " — \"" + aes[0] + "\"");

            for (String cid : summary.eligibleCards) {
                final CardNarrative c = buildCard(cid, in, summary, era, aes, leadTopicId, leadTopic, leadArtist, leadGenre, nightPct, ru);
                if (c != null && !c.evidenceIds.isEmpty()) {
                    n.cards.add(c);
                }
            }
            return n;
        }

        public static CardNarrative buildSingleCard(String cid, IosgramWrappedCore.SummaryInput in, IosgramWrappedCore.WrappedSummaryV1 summary) {
            final WrappedNarrativeV1 all = build(in, summary);
            return all.findCard(cid);
        }

        private static CardNarrative buildCard(String cid, IosgramWrappedCore.SummaryInput in,
                                               IosgramWrappedCore.WrappedSummaryV1 s,
                                               String era, String[] aes, String leadTopicId, String leadTopic,
                                               String leadArtist, String leadGenre, int nightPct, boolean ru) {
            final CardNarrative c = new CardNarrative();
            c.id = cid;
            final int denom = Math.max(1, in.sentMessages);

            if ("decade".equals(cid)) {
                c.eyebrow = ru ? "Твоя эпоха" : "Your Era";
                c.title = era;
                c.subtitle = ru
                    ? "Собрано по музыке, темам, гаджетам и ритму переписки"
                    : "Derived from your music, topics, devices, and chat rhythm";
                final StringBuilder b = new StringBuilder();
                if (ru) {
                    b.append("Если переложить твой ").append(in.year).append("-й в культурную эпоху, ближе всего звучат ").append(era).append(". ");
                    if (!leadArtist.isEmpty()) b.append("Тон задавала музыка вокруг ").append(leadArtist).append(". ");
                    b.append("В разговорах чаще всего возвращалась тема «").append(leadTopic).append("».");
                } else {
                    b.append("Translated into a cultural era, your ").append(in.year).append(" feels closest to ").append(era).append(". ");
                    if (!leadArtist.isEmpty()) b.append("Music around ").append(leadArtist).append(" set the tone. ");
                    b.append("Your chats kept circling back to ").append(leadTopic).append(".");
                }
                c.body = b.toString();
                c.accentHex = "#F3CA7E";
                c.palette.addAll(Arrays.asList("#F3CA7E", "#3B4A62", "#C98B63", "#1A2230", "#E8DFD1"));
                c.moodTags.addAll(Arrays.asList(era, leadTopic, nightPct >= 20 ? (ru ? "полуночник" : "night owl") : (ru ? "дневной ритм" : "daylight")));
                addEvMatching(c, s, "Артист:", "Artist:", "Жанры:", "Genres:", "Тема", "Topic", "Отправлено", "Sent");
                c.imageQueries.add(eraQuery(era));
                c.imageQueries.add(aes[2]);
                c.imageQueries.add(topicQuery(leadTopicId));
                c.composition.layout = "HERO_STRIP";
                c.composition.scene = "HERO_FOREST";
                c.composition.imageCount = 3;
                c.composition.aspects.addAll(Arrays.asList("landscape", "square", "square"));
                c.confidence = in.topArtists.isEmpty() && in.entities.isEmpty() ? "low" : "medium";
                return c;
            }

            if ("aesthetic_core".equals(cid)) {
                c.eyebrow = ru ? "Эстетика года" : "Aesthetic Core";
                c.title = aes[0];
                c.subtitle = aes[1];
                c.body = ru
                    ? ("По сочетанию тем, музыки и визуальных привычек твой год тяготеет к «" + aes[0] + "». "
                        + "Вместо одной случайной метки ниже — тройка ближайших оттенков, из которых сложился твой вайб.")
                    : ("Combining your topics, music, and visual habits, your year leans toward \"" + aes[0] + "\". "
                        + "Below are the three closest aesthetic shades shaping your mood.");
                c.accentHex = aes[3];
                c.palette.addAll(Arrays.asList(aes[3], "#243040", "#B9C9D8", "#E6D5C3", "#121923"));
                c.candidates.add(new CandidateScore(aes[0], 78));
                c.candidates.add(new CandidateScore(aes[4], 54));
                c.candidates.add(new CandidateScore(aes[5], 36));
                s.knownNumbers.add(78L); s.knownNumbers.add(54L); s.knownNumbers.add(36L);
                c.takeaways.add(ru ? ("Ведущая тема: " + leadTopic) : ("Lead topic: " + leadTopic));
                if (!leadGenre.isEmpty()) c.takeaways.add(ru ? ("Звук: " + leadGenre) : ("Sound: " + leadGenre));
                c.moodTags.addAll(Arrays.asList(aes[0], aes[4], aes[5]));
                addEvMatching(c, s, "Жанры:", "Genres:", "Тема", "Topic", "Эстетика", "Aesthetic", "Отправлено", "Sent");
                c.imageQueries.add(aes[2]);
                c.imageQueries.add(aes[6]);
                c.imageQueries.add(topicQuery(leadTopicId));
                c.composition.layout = "ASYM_MASONRY";
                c.composition.scene = "AIRY_CLOUDS";
                c.composition.imageCount = 3;
                c.composition.aspects.addAll(Arrays.asList("portrait", "square", "square"));
                c.confidence = in.entities.size() >= 2 || !in.topGenres.isEmpty() ? "medium" : "low";
                return c;
            }

            if ("life_seasons".equals(cid)) {
                c.eyebrow = ru ? "Главы года" : "Seasons of the Year";
                c.title = ru ? "Четыре ритма " + in.year + "-го" : "Four Rhythms of " + in.year;
                final int[] qSum = new int[4];
                for (int m = 0; m < 12; m++) qSum[m / 3] += in.byMonth[m];
                int peakQ = 0;
                for (int q = 1; q < 4; q++) if (qSum[q] > qSum[peakQ]) peakQ = q;
                final String[] qNames = ru
                    ? new String[]{"Зима — ранняя весна", "Весна — начало лета", "Лето — старт осени", "Осень — финал года"}
                    : new String[]{"Q1 · Winter–Spring", "Q2 · Spring–Summer", "Q3 · Summer–Autumn", "Q4 · Autumn–Winter"};
                for (int q = 0; q < 4; q++) s.knownNumbers.add((long) qSum[q]);
                c.subtitle = ru
                    ? ("Пик пришёлся на " + qNames[peakQ].toLowerCase(Locale.ROOT) + " (" + IosgramWrappedCore.SummaryBuilder.monthName(in.peakMonth, true) + ")")
                    : ("Peaked in " + qNames[peakQ] + " (" + IosgramWrappedCore.SummaryBuilder.monthName(in.peakMonth, false) + ")");
                c.body = ru
                    ? ("Год шёл волнами: самый плотный отрезок — " + qNames[peakQ] + ". "
                        + "Ниже видно, как менялись твои темпы и темы от января к декабрю.")
                    : ("Your year moved in waves, peaking in " + qNames[peakQ] + ". "
                        + "Each quarter carried its own tempo and focus from January to December.");
                for (int q = 0; q < 4; q++) {
                    final String qt = topTopicInQuarter(in, q, ru);
                    c.takeaways.add(qNames[q] + ": " + qSum[q] + (ru ? " сообщ." : " msgs") + (qt.isEmpty() ? "" : " — " + qt));
                }
                c.accentHex = "#7AC8B0";
                c.palette.addAll(Arrays.asList("#82C6FF", "#7AC8B0", "#F3CA7E", "#D98A6C"));
                addEvMatching(c, s, "Пиковый час", "Peak hour", "Активных дней", "Active days", "Выросли", "Rose");
                c.imageQueries.add("snowy blue hour pine forest aesthetic photography");
                c.imageQueries.add("warm golden hour spring window light film photo");
                c.imageQueries.add("rainy autumn city street reflections 35mm film");
                c.imageQueries.add("cozy winter warm lamp evening desk aesthetic");
                c.composition.layout = "QUAD_GRID";
                c.composition.scene = "AIRY_CLOUDS";
                c.composition.imageCount = 4;
                c.composition.aspects.addAll(Arrays.asList("square", "square", "square", "square"));
                c.confidence = in.activeDays >= 60 ? "high" : "medium";
                return c;
            }

            if ("interest_timeline".equals(cid)) {
                c.eyebrow = ru ? "Эволюция интересов" : "Interest Timeline";
                c.title = ru ? "Что пришло, а что осталось" : "What Stayed and What Shifted";
                c.subtitle = ru ? ("Ось года — «" + leadTopic + "»") : ("Anchored by " + leadTopic);
                c.body = ru
                    ? ("Интересы редко стоят на месте: одни темы держали фон все двенадцать месяцев, другие внезапно вспыхивали и так же тихо отступали.")
                    : ("Interests rarely stay flat: some themes hummed all twelve months while others sparked sharply and faded.");
                if (!s.topicEvergreen.isEmpty()) c.takeaways.add((ru ? "Весь год: " : "Evergreen: ") + IosgramWrappedCore.SummaryBuilder.joinTopicTitlesWithKeywords(s.topicEvergreen, in, ru));
                if (!s.topicRising.isEmpty()) c.takeaways.add((ru ? "Выросло: " : "Rising: ") + IosgramWrappedCore.SummaryBuilder.joinTopicTitlesWithKeywords(s.topicRising, in, ru));
                if (!s.topicSpike.isEmpty()) c.takeaways.add((ru ? "Вспышки: " : "Spikes: ") + IosgramWrappedCore.SummaryBuilder.joinTopicTitlesWithKeywords(s.topicSpike, in, ru));
                if (!s.topicFading.isEmpty()) c.takeaways.add((ru ? "Стихло: " : "Faded: ") + IosgramWrappedCore.SummaryBuilder.joinTopicTitlesWithKeywords(s.topicFading, in, ru));
                c.accentHex = "#6EC1E4";
                c.palette.addAll(Arrays.asList("#6EC1E4", "#5AD4AC", "#F3CA7E", "#E88D72"));
                addEvMatching(c, s, "Тема", "Topic", "Выросли", "Rose", "Стихли", "Faded", "Держались", "Steady");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "FROST_CANVAS";
                c.composition.imageCount = 0;
                c.confidence = in.globalTopics.size() >= 4 ? "high" : "medium";
                return c;
            }

            if ("music_persona".equals(cid)) {
                c.eyebrow = ru ? "Саундтрек года" : "Soundtrack";
                c.title = !leadArtist.isEmpty() ? leadArtist : (!leadGenre.isEmpty() ? leadGenre : (ru ? "Музыка в эфире" : "Music in Rotation"));
                c.subtitle = !leadGenre.isEmpty()
                    ? (ru ? ("Главный жанр — " + leadGenre) : ("Top genre — " + leadGenre))
                    : (ru ? "По плееру, профилю, лайкам и упоминаниям" : "From player, profile, likes, and chat mentions");
                c.body = ru
                    ? ("Музыка в этом году собиралась честно из всех доступных сигналов: прослушивания в плеере, избранные треки, профиль и то, что ты кидал(а) или обсуждал(а) в чатах.")
                    : ("Your soundtrack combines every real signal: player listens, liked and profile tracks, plus songs shared and mentioned in chats.");
                if (!in.topTracks.isEmpty()) c.takeaways.add((ru ? "Главный трек: " : "Top track: ") + in.topTracks.get(0).label);
                if (in.topArtists.size() >= 2) c.takeaways.add((ru ? "Рядом: " : "Also frequent: ") + in.topArtists.get(1).label);
                if (!in.musicSources.isEmpty()) c.moodTags.addAll(in.musicSources.subList(0, Math.min(3, in.musicSources.size())));
                c.accentHex = "#E88D72";
                c.palette.addAll(Arrays.asList("#E88D72", "#9D7CE8", "#2B223B", "#F3CA7E"));
                addEvMatching(c, s, "Артист:", "Artist:", "Трек:", "Track:", "Жанры:", "Genres:");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "AURORA_NIGHT";
                c.composition.imageCount = 0; // Uses L0 real covers via IosgramWrappedArtLoader
                c.confidence = !in.topTracks.isEmpty() ? "high" : "medium";
                return c;
            }

            if ("culture_shelf".equals(cid)) {
                c.eyebrow = ru ? "Культурная полка" : "Culture Shelf";
                c.title = ru ? "Миры, в которых ты жил(а)" : "Worlds You Lived In";
                c.subtitle = ru ? "Игры, кино, аниме, книги, гаджеты и площадки" : "Games, film, anime, books, gear, and platforms";
                final StringBuilder names = new StringBuilder();
                for (int i = 0; i < Math.min(4, in.entities.size()); i++) {
                    if (i > 0) names.append(", ");
                    names.append(in.entities.get(i).label);
                    c.moodTags.add(in.entities.get(i).label);
                }
                c.body = ru
                    ? ("Даже короткие упоминания в переписке складываются в точную полку вкуса: " + (names.length() > 0 ? names : "ссылки и находки года") + ".")
                    : ("Even brief mentions in chat build an unmistakable shelf of taste: " + (names.length() > 0 ? names : "links and discoveries of the year") + ".");
                for (int i = 0; i < Math.min(4, in.entities.size()); i++) {
                    final IosgramWrappedCore.CountItem en = in.entities.get(i);
                    c.takeaways.add(en.label + " — " + IosgramWrappedEntities.topKindLabel(en.extra, ru) + " (" + en.count + ")");
                }
                c.accentHex = "#B497FF";
                c.palette.addAll(Arrays.asList("#B497FF", "#5AD4AC", "#23293A", "#F3CA7E"));
                addEvMatching(c, s, "Игра", "Game", "Кино", "Film", "Аниме", "Anime", "Книга", "Book", "Техника", "Tech", "ссылки", "links");
                if (!in.entities.isEmpty()) c.imageQueries.add(in.entities.get(0).label + " aesthetic atmospheric photography");
                if (in.entities.size() >= 2) c.imageQueries.add(in.entities.get(1).label + " moodboard aesthetic");
                c.imageQueries.add("cozy vintage shelf books vinyl camera aesthetic");
                c.composition.layout = "COLLAGE_FLOAT";
                c.composition.scene = "FROST_CANVAS";
                c.composition.imageCount = 3;
                c.composition.aspects.addAll(Arrays.asList("portrait", "square", "portrait"));
                c.confidence = in.entities.size() >= 4 ? "high" : "medium";
                return c;
            }

            if ("inner_language".equals(cid)) {
                c.eyebrow = ru ? "Внутренний язык" : "Inner Language";
                final int lowerPct = IosgramWrappedCore.SummaryBuilder.pct(in.lowercaseMsgs, denom);
                final int shortPct = IosgramWrappedCore.SummaryBuilder.pct(in.shortMsgs, denom);
                final int avgChars = (int) (in.charsWritten / denom);
                c.title = lowerPct >= 65
                    ? (ru ? "Тихий строчный шрифт" : "All-Lowercase Cadence")
                    : (shortPct >= 55 ? (ru ? "Телеграфная подача" : "Rapid-Fire Lines")
                    : (avgChars >= 70 ? (ru ? "Развёрнутые письма" : "Long-Form Thinker")
                    : (ru ? "Живой баланс реплик" : "Balanced Conversation")));
                c.subtitle = ru
                    ? ("Среднее сообщение — " + avgChars + " симв., коротких " + shortPct + "%, со строчной " + lowerPct + "%")
                    : ("Avg message " + avgChars + " chars, " + shortPct + "% short, " + lowerPct + "% lowercase");
                c.body = ru
                    ? ("У каждого человека в Telegram есть свой почерк: длина реплик, привычка писать сериями подряд, любимые фразы и один-два эмодзи, которые заменяют целый абзац.")
                    : ("Everyone has a Telegram fingerprint: line length, rapid bursts, recurring phrases, and a couple of emoji doing the work of a paragraph.");
                if (in.includePhrases) {
                    for (int i = 0; i < Math.min(3, in.topPhrases.size()); i++) {
                        c.takeaways.add("«" + in.topPhrases.get(i).label + "» ×" + in.topPhrases.get(i).count);
                    }
                }
                c.accentHex = "#63D2FF";
                c.palette.addAll(Arrays.asList("#63D2FF", "#A7B8CC", "#1B2838", "#F3CA7E"));
                addEvMatching(c, s, "Средняя длина", "Avg length", "фразы", "phrases", "эмодзи", "emoji");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "FROST_CANVAS";
                c.composition.imageCount = 0;
                c.confidence = "high";
                return c;
            }

            if ("rhythm_chronotype".equals(cid)) {
                c.eyebrow = ru ? "Ритм и хронотип" : "Rhythm & Chronotype";
                c.title = nightPct >= 28
                    ? (ru ? "Хранитель глубокой ночи" : "Late-Night Keeper")
                    : (in.peakHour >= 6 && in.peakHour <= 11 ? (ru ? "Утренний старт" : "Morning Starter")
                    : (in.peakHour >= 12 && in.peakHour <= 17 ? (ru ? "Дневной темп" : "Daylight Pulse")
                    : (ru ? "Вечерний собеседник" : "Evening Conversationalist")));
                c.subtitle = ru
                    ? ("Пик в " + String.format(Locale.US, "%02d:00", in.peakHour) + ", серия " + in.longestStreak + " дн., индекс " + s.activityIndex + "/100")
                    : ("Peak at " + String.format(Locale.US, "%02d:00", in.peakHour) + ", " + in.longestStreak + "-day streak, index " + s.activityIndex + "/100");
                final StringBuilder b = new StringBuilder();
                if (ru) {
                    b.append("Чаще всего ты выходишь в эфир около ").append(String.format(Locale.US, "%02d:00", in.peakHour)).append(". ");
                    b.append("Всего накопилось ").append(in.activeDays).append(" активных дней из года");
                    if (in.zeroGapDays >= 2) b.append(", а самая длинная пауза тишины длилась ").append(in.zeroGapDays).append(" дн.");
                    b.append(".");
                } else {
                    b.append("Your busiest hour is around ").append(String.format(Locale.US, "%02d:00", in.peakHour)).append(". ");
                    b.append("You logged ").append(in.activeDays).append(" active days");
                    if (in.zeroGapDays >= 2) b.append(", with a longest quiet break of ").append(in.zeroGapDays).append(" days");
                    b.append(".");
                }
                c.body = b.toString();
                if (in.busiestDayCount > 0 && !in.busiestDayKey.isEmpty()) {
                    c.takeaways.add((ru ? "Рекордный день: " : "Peak day: ") + in.busiestDayKey + " (" + in.busiestDayCount + ")");
                }
                if (in.callsCount > 0) {
                    c.takeaways.add((ru ? "Звонки: " : "Calls: ") + IosgramWrappedCore.SummaryBuilder.formatCallSummary(in.callsCount, in.callMinutes, ru));
                }
                if (in.voiceCount > 0) {
                    c.takeaways.add((ru ? "Голосовые: " : "Voice notes: ") + in.voiceCount + " (" + (in.voiceSeconds / 60) + (ru ? " мин)" : " min)"));
                }
                c.accentHex = "#82C6FF";
                c.palette.addAll(Arrays.asList("#82C6FF", "#F3CA7E", "#122136", "#5AD4AC"));
                addEvMatching(c, s, "Пиковый час", "Peak hour", "Ночных", "Night", "Активных дней", "Active days", "Звонков", "calls", "пауза", "quiet");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "AURORA_NIGHT";
                c.composition.imageCount = 0;
                c.confidence = "high";
                return c;
            }

            if ("day_vs_night".equals(cid)) {
                final List<Map.Entry<String, Integer>> dt = IosgramWrappedCore.SummaryBuilder.sortMapDesc(in.dayTopics);
                final List<Map.Entry<String, Integer>> nt = IosgramWrappedCore.SummaryBuilder.sortMapDesc(in.nightTopics);
                final String dId = dt.isEmpty() ? "" : dt.get(0).getKey();
                final String nRawId = nt.isEmpty() ? "" : nt.get(0).getKey();
                final boolean sameLead = !dId.isEmpty() && dId.equals(nRawId);
                final String nId = sameLead ? IosgramWrappedCore.SummaryBuilder.pickDistinctNightTopic(in, dId) : nRawId;
                final String dayT = dId.isEmpty() ? (ru ? "дела и планы" : "daily plans") : IosgramWrappedCore.SummaryBuilder.topicTitleWithKeywords(dId, in, ru);
                final String nightT = nId.isEmpty() ? (ru ? "разговоры по душам" : "late thoughts") : IosgramWrappedCore.SummaryBuilder.topicTitleWithKeywords(nId, in, ru);
                final int dAvg = in.dayTextMsgs > 0 ? (int) (in.dayChars / in.dayTextMsgs) : (int) (in.charsWritten / denom);
                final int nAvg = in.nightTextMsgs > 0 ? (int) (in.nightChars / in.nightTextMsgs) : dAvg;
                c.eyebrow = ru ? "Днём и ночью" : "Day vs Night";
                c.title = ru ? "Две версии тебя" : "Two Versions of You";
                c.subtitle = ru ? ("После полуночи — " + nightPct + "% всех сообщений") : (nightPct + "% of all messages happen after midnight");
                if (sameLead && !nId.isEmpty()) {
                    c.body = ru
                        ? ("И днём, и ночью тон задаёт «" + dayT + "», но после полуночи сильнее всего прибавляет «" + nightT + "» (днём в среднем " + dAvg + " симв., ночью — " + nAvg + " симв.).")
                        : ("Both day and night stay anchored in " + dayT + ", yet past midnight " + nightT + " surges noticeably (day avg " + dAvg + " chars vs night " + nAvg + " chars).");
                } else {
                    c.body = ru
                        ? ("При дневном свете в чатах лидирует «" + dayT + "» (в среднем " + dAvg + " симв.), а после полуночи фокус смещается к «" + nightT + "» (" + nAvg + " симв.).")
                        : ("In daylight chats lean toward " + dayT + " (avg " + dAvg + " chars), while past midnight focus shifts to " + nightT + " (" + nAvg + " chars).");
                }
                c.takeaways.add((ru ? "День: " : "Day: ") + dayT + " (" + dAvg + (ru ? " симв.)" : " chars)"));
                c.takeaways.add((ru ? (sameLead ? "Ночной перевес: " : "Ночь: ") : (sameLead ? "Night surge: " : "Night: ")) + nightT + " (" + nAvg + (ru ? " симв.)" : " chars)"));
                c.accentHex = "#6B8AFF";
                c.palette.addAll(Arrays.asList("#F3CA7E", "#82C6FF", "#1C2448", "#6B8AFF"));
                addEvMatching(c, s, "Днём", "Day", "Ночных", "Night messages");
                c.imageQueries.add("morning sunlight iced coffee ceramic cup wooden desk window");
                c.imageQueries.add("rainy midnight city apartment window glowing warm lamp bokeh");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "AURORA_NIGHT";
                c.composition.imageCount = 2;
                c.composition.aspects.addAll(Arrays.asList("portrait", "portrait"));
                c.confidence = in.nightMessages >= 40 ? "high" : "medium";
                return c;
            }

            if (cid.startsWith("person_")) {
                final String pid = cid.substring("person_".length());
                final IosgramWrappedCore.PeerSummary ps = s.peerById.get(pid);
                if (ps == null) return null;
                c.eyebrow = ru ? "Ключевой человек" : "Key Person";
                c.title = "{{" + pid + "}}";
                final StringBuilder sub = new StringBuilder();
                if (ru) {
                    sub.append(ps.sent).append(" от тебя");
                    if (ps.recv > 0) sub.append(", ").append(ps.recv).append(" в ответ");
                    sub.append(" · ").append(ps.activeDays).append(" дн. вместе");
                } else {
                    sub.append(ps.sent).append(" sent");
                    if (ps.recv > 0) sub.append(", ").append(ps.recv).append(" received");
                    sub.append(" · ").append(ps.activeDays).append(" active days");
                }
                c.subtitle = sub.toString();
                final StringBuilder b = new StringBuilder();
                if (ru) {
                    b.append("Один из главных диалогов твоего ").append(in.year).append("-го");
                    if (!ps.sharedTopics.isEmpty()) {
                        b.append(": чаще всего вы касались тем «")
                            .append(IosgramWrappedCore.SummaryBuilder.joinTopicTitlesWithKeywords(ps.sharedTopics, in, true)).append("»");
                    }
                    b.append(".");
                    if (ps.callsCount > 0) {
                        b.append(" Плюс ").append(IosgramWrappedCore.SummaryBuilder.formatCallSummary(ps.callsCount, ps.callMinutes, true)).append(".");
                    }
                    if ("outgoing_only".equals(ps.scope)) {
                        b.append(" По этому чату собраны только твои исходящие сообщения.");
                    }
                } else {
                    b.append("One of the anchor conversations of your ").append(in.year);
                    if (!ps.sharedTopics.isEmpty()) {
                        b.append(", orbiting ")
                            .append(IosgramWrappedCore.SummaryBuilder.joinTopicTitlesWithKeywords(ps.sharedTopics, in, false));
                    }
                    b.append(".");
                    if (ps.callsCount > 0) {
                        b.append(" Plus ").append(IosgramWrappedCore.SummaryBuilder.formatCallSummary(ps.callsCount, ps.callMinutes, false)).append(".");
                    }
                    if ("outgoing_only".equals(ps.scope)) {
                        b.append(" Based on your outgoing messages only for this chat.");
                    }
                }
                c.body = b.toString();
                if (!ps.exclusiveTopics.isEmpty()) {
                    c.takeaways.add((ru ? "Особенно часто именно здесь: " : "Distinctive here: ")
                        + IosgramWrappedCore.SummaryBuilder.joinTopicTitlesWithKeywords(ps.exclusiveTopics, in, ru));
                }
                if (!ps.sharedArtists.isEmpty()) {
                    c.takeaways.add((ru ? "Общая музыка: " : "Shared music: ")
                        + IosgramWrappedCore.SummaryBuilder.joinStrings(ps.sharedArtists, 3));
                }
                for (String tid : ps.sharedTopics) {
                    if (c.moodTags.size() < 4) c.moodTags.add(IosgramWrappedCore.SummaryBuilder.topicTitle(tid, ru));
                }
                final String[] accents = {"#F3A683", "#7ED6DF", "#B8A9FF", "#78E08F", "#F8C291"};
                final int idx = Math.max(0, Math.min(accents.length - 1, ("p1".equals(pid) ? 0 : "p2".equals(pid) ? 1 : 2)));
                c.accentHex = accents[idx];
                c.palette.addAll(Arrays.asList(accents[idx], "#273549", "#DCE7F3", "#F3CA7E"));
                addEvMatching(c, s, "{{" + pid + "}}:", "Отправлено", "Sent");
                if (!ps.sharedArtists.isEmpty()) {
                    c.imageQueries.add(ps.sharedArtists.get(0) + " band concert stage photo");
                } else if (!ps.sharedTopics.isEmpty()) {
                    c.imageQueries.add(topicQuery(ps.sharedTopics.get(0)));
                } else {
                    c.imageQueries.add("cozy coffee shop two ceramic cups wooden table evening");
                }
                c.imageQueries.add(ps.nightSharePct >= 22
                    ? "cozy bedroom fairy lights midnight rain window bokeh"
                    : "two friends walking city sidewalk golden hour sunset");
                c.composition.layout = "ASYM_MASONRY";
                c.composition.scene = ps.nightSharePct >= 25 ? "AURORA_NIGHT" : "AIRY_CLOUDS";
                c.composition.imageCount = 2;
                c.composition.aspects.addAll(Arrays.asList("square", "square"));
                c.confidence = "bidirectional".equals(ps.scope) ? "high" : "medium";
                return c;
            }

            if ("internet_persona".equals(cid)) {
                c.eyebrow = ru ? "Интернет-персонаж" : "Digital Persona";
                final int[] ax = s.personaAxes;
                int maxIdx = 0;
                for (int i = 1; i < 4; i++) if (ax[i] > ax[maxIdx]) maxIdx = i;
                final String[] titles = ru
                    ? new String[]{"Куратор систем", "Визуальный коллекционер", "Душа орбиты", "Ночной архивариус"}
                    : new String[]{"Systems Curator", "Visual Collector", "Orbit Connector", "Midnight Archivist"};
                c.title = titles[maxIdx];
                c.subtitle = ru ? "Четыре оси по твоим реальным темам, медиа и темпу" : "Four axes from your real topics, media, and tempo";
                c.body = ru
                    ? ("Твой профиль складывается не из одного ярлыка, а из баланса четырёх сторон: аналитики, визуальности, общительности и рефлексии.")
                    : ("Your profile isn't a single label — it's a balance of four axes: analytical, visual, social, and nostalgic.");
                c.takeaways.add((ru ? "Аналитика: " : "Analytical: ") + ax[0] + "/100");
                c.takeaways.add((ru ? "Визуал: " : "Visual: ") + ax[1] + "/100");
                c.takeaways.add((ru ? "Общение: " : "Social: ") + ax[2] + "/100");
                c.takeaways.add((ru ? "Рефлексия: " : "Reflective: ") + ax[3] + "/100");
                c.accentHex = "#9D7CE8";
                c.palette.addAll(Arrays.asList("#9D7CE8", "#63D2FF", "#5AD4AC", "#F3CA7E"));
                addEvMatching(c, s, "Отправлено", "Sent", "Средняя длина", "Avg length", "Тема", "Topic");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "LIGHT_FESTIVE";
                c.composition.imageCount = 0;
                c.confidence = "medium";
                return c;
            }

            if ("unexpected_discoveries".equals(cid)) {
                c.eyebrow = ru ? "Неожиданные находки" : "Unexpected Finds";
                c.title = ru ? "То, что бросается в глаза" : "What Stands Out";
                c.subtitle = ru ? "Наблюдения из пересечений цифр и тем" : "Patterns hiding across your metrics";
                c.body = ru
                    ? ("Когда смотришь на весь год целиком, всплывают детали, которые теряются в ленте одного вечера.")
                    : ("Stepping back to view the whole year reveals quirks that hide inside any single day.");
                if (!s.coincidences.isEmpty()) c.takeaways.add(s.coincidences.get(0));
                if (!s.topicSpike.isEmpty()) {
                    c.takeaways.add((ru ? "Резкий всплеск интереса: " : "Sharp surge: ")
                        + IosgramWrappedCore.SummaryBuilder.joinTopicTitles(s.topicSpike, ru));
                }
                if (in.zeroGapDays >= 3) {
                    c.takeaways.add((ru ? "Самая длинная тишина: " : "Longest quiet stretch: ") + in.zeroGapDays + (ru ? " дн." : " days"));
                }
                if (c.takeaways.isEmpty() && in.busiestDayCount > 0) {
                    c.takeaways.add((ru ? "Вспышка активности: " : "Activity spike: ") + in.busiestDayKey + " (" + in.busiestDayCount + ")");
                }
                c.accentHex = "#5AD4AC";
                c.palette.addAll(Arrays.asList("#5AD4AC", "#82C6FF", "#20333B", "#F3CA7E"));
                addEvMatching(c, s, "синхронно", "together", "вспышки", "spikes", "пауза", "quiet", "насыщенный", "Busiest");
                c.imageQueries.add("minimalist optical prism glass light refraction aesthetic");
                c.imageQueries.add(topicQuery(leadTopicId));
                c.composition.layout = "COLLAGE_FLOAT";
                c.composition.scene = "AIRY_CLOUDS";
                c.composition.imageCount = 2;
                c.composition.aspects.addAll(Arrays.asList("portrait", "square"));
                c.confidence = "medium";
                return c;
            }

            if ("recurring_motifs".equals(cid)) {
                c.eyebrow = ru ? "Повторяющиеся мотивы" : "Recurring Motifs";
                c.title = ru ? "Слова-якоря года" : "Anchors of the Year";
                c.subtitle = ru ? "Символы и образы, к которым ты возвращался(ась)" : "Symbols and ideas you kept returning to";
                final List<String> tags = new ArrayList<>();
                if (in.includePhrases) {
                    for (int i = 0; i < Math.min(3, in.topPhrases.size()); i++) tags.add(in.topPhrases.get(i).label);
                }
                for (int i = 0; i < Math.min(3, in.entities.size()) && tags.size() < 5; i++) tags.add(in.entities.get(i).label);
                for (int i = 0; i < Math.min(3, in.topWords.size()) && tags.size() < 5; i++) tags.add(in.topWords.get(i).label);
                c.moodTags.addAll(tags);
                c.body = ru
                    ? ("Из повторов складывается память о годе: эти фразы, образы и находки мелькали в твоих сообщениях чаще остальных.")
                    : ("Repetition is how memory forms: these phrases, references, and objects kept surfacing across your year.");
                for (String tg : tags) c.takeaways.add(tg);
                c.accentHex = "#F3CA7E";
                c.palette.addAll(Arrays.asList("#F3CA7E", "#E88D72", "#2D2926", "#D9D2C5"));
                addEvMatching(c, s, "фразы", "phrases", "эмодзи", "emoji", "Тема", "Topic", "Отправлено", "Sent");
                c.imageQueries.add("editorial scrapbook moodboard film strips objects aesthetic");
                c.imageQueries.add(aes[2]);
                c.composition.layout = "HERO_STRIP";
                c.composition.scene = "FROST_CANVAS";
                c.composition.imageCount = 2;
                c.composition.aspects.addAll(Arrays.asList("landscape", "square"));
                c.confidence = "medium";
                return c;
            }

            if ("unusual_coincidences".equals(cid)) {
                c.eyebrow = ru ? "Совпадения" : "Coincidences";
                c.title = ru ? "Скрытые рифмы месяцев" : "Hidden Monthly Rhymes";
                c.subtitle = ru ? "Статистически заметные совпадения без домыслов" : "Real month-by-month correlations";
                c.body = ru
                    ? ("Мы сравнили помесячные кривые твоих тем и нашли пары, которые удивительно точно повторяли траекторию друг друга.")
                    : ("Comparing monthly curves across your topics uncovered pairs moving in uncanny lockstep.");
                c.takeaways.addAll(s.coincidences);
                c.accentHex = "#A29BFE";
                c.palette.addAll(Arrays.asList("#A29BFE", "#74B9FF", "#1F2235", "#F3CA7E"));
                addEvMatching(c, s, "синхронно", "together", "тихие", "quietest", "Тема", "Topic");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "AURORA_NIGHT";
                c.composition.imageCount = 0;
                c.confidence = "medium";
                return c;
            }

            if ("social_orbits".equals(cid)) {
                c.eyebrow = ru ? "Орбиты общения" : "Social Orbits";
                c.title = ru ? "Твоя карта Telegram" : "Your Telegram Map";
                c.subtitle = ru ? "Группы, любимые каналы и личное пространство" : "Groups, favorite channels, and your own corner";
                c.body = ru
                    ? ("Вокруг личных диалогов крутится второй слой года — активные группы, каналы, из которых ты чаще всего пересылал(а) посты, и собственные проекты.")
                    : ("Around your DMs orbits a second layer of the year — active groups, channels you forwarded most, and your own corner.");
                if (!in.topGroups.isEmpty()) c.takeaways.add((ru ? "Главная группа: " : "Top group: ") + in.topGroups.get(0).label);
                if (in.includeChannels && !in.favChannels.isEmpty()) {
                    c.takeaways.add((ru ? "Любимый канал: " : "Top channel: ") + in.favChannels.get(0).label);
                }
                if (!in.ownChannels.isEmpty()) {
                    c.takeaways.add((ru ? "Свой канал: " : "Own channel: ") + in.ownChannels.get(0).label + " (" + in.ownChannels.get(0).count + (ru ? " постов)" : " posts)"));
                }
                c.accentHex = "#74B9FF";
                c.palette.addAll(Arrays.asList("#74B9FF", "#5AD4AC", "#1A2940", "#F3CA7E"));
                addEvMatching(c, s, "Любимые каналы", "Favorite channels", "группы", "groups", "Свой канал", "Own channel", "Отправлено", "Sent");
                c.composition.layout = "EDITORIAL_SPLIT";
                c.composition.scene = "LIGHT_FESTIVE";
                c.composition.imageCount = 0;
                c.confidence = "high";
                return c;
            }

            if ("year_evolution".equals(cid)) {
                c.eyebrow = ru ? "Январь → Декабрь" : "January → December";
                c.title = ru ? "Как ты изменился(ась)" : "How the Year Shifted You";
                c.subtitle = ru ? "Сравнение старта и финала года" : "Start of the year vs. year-end";
                final StringBuilder b = new StringBuilder();
                if (ru) {
                    if (in.prevYearMessages > 0) {
                        final int diffPct = (int) Math.round(((in.sentMessages - in.prevYearMessages) * 100.0) / in.prevYearMessages);
                        b.append("По сравнению с прошлым годом переписка изменилась на ").append(diffPct >= 0 ? "+" : "").append(diffPct).append("%. ");
                    }
                    if (!s.topicFading.isEmpty()) {
                        b.append("В начале года громче звучали «").append(IosgramWrappedCore.SummaryBuilder.joinTopicTitles(s.topicFading, true)).append("». ");
                    }
                    if (!s.topicRising.isEmpty()) {
                        b.append("К зиме на первый план вышли «").append(IosgramWrappedCore.SummaryBuilder.joinTopicTitles(s.topicRising, true)).append("».");
                    }
                    if (b.length() == 0) b.append("Твой темп сохранял ровную линию весь год.");
                } else {
                    if (in.prevYearMessages > 0) {
                        final int diffPct = (int) Math.round(((in.sentMessages - in.prevYearMessages) * 100.0) / in.prevYearMessages);
                        b.append("Compared to last year, messaging shifted by ").append(diffPct >= 0 ? "+" : "").append(diffPct).append("%. ");
                    }
                    if (!s.topicFading.isEmpty()) {
                        b.append("Earlier in the year you leaned toward ").append(IosgramWrappedCore.SummaryBuilder.joinTopicTitles(s.topicFading, false)).append(". ");
                    }
                    if (!s.topicRising.isEmpty()) {
                        b.append("By year-end ").append(IosgramWrappedCore.SummaryBuilder.joinTopicTitles(s.topicRising, false)).append(" took the lead.");
                    }
                    if (b.length() == 0) b.append("Your pace stayed remarkably steady all year.");
                }
                c.body = b.toString();
                c.accentHex = "#F3CA7E";
                c.palette.addAll(Arrays.asList("#82C6FF", "#F3CA7E", "#192638", "#5AD4AC"));
                addEvMatching(c, s, "Выросли", "Rose", "Стихли", "Faded", "прошлым годом", "last year", "Активных дней", "Active days");
                c.imageQueries.add("winter sunrise over misty snowy horizon aesthetic film");
                c.imageQueries.add("sparkling city lights dusk minimal photography");
                c.composition.layout = "HERO_STRIP";
                c.composition.scene = "LIGHT_FESTIVE";
                c.composition.imageCount = 2;
                c.composition.aspects.addAll(Arrays.asList("landscape", "square"));
                c.confidence = in.prevYearMessages > 0 ? "high" : "medium";
                return c;
            }
            return null;
        }

        private static void addEvMatching(CardNarrative c, IosgramWrappedCore.WrappedSummaryV1 s, String... needles) {
            for (String needle : needles) {
                for (Map.Entry<String, String> e : s.evidence.entrySet()) {
                    if (e.getValue().contains(needle) && !c.evidenceIds.contains(e.getKey())) {
                        c.evidenceIds.add(e.getKey());
                        if (c.evidenceIds.size() >= 4) return;
                        break;
                    }
                }
            }
            if (c.evidenceIds.isEmpty() && !s.evidence.isEmpty()) {
                c.evidenceIds.add(s.evidence.keySet().iterator().next());
            }
        }

        private static String inferDecade(IosgramWrappedCore.SummaryInput in, boolean ru) {
            final String all = buildSignalBlob(in);
            if (all.contains("frutiger") || all.contains("ipod") || all.contains("cybershot") || all.contains("psp")
                    || all.contains("y2k") || all.contains("digicam") || all.contains("nu-metal") || all.contains("emo")
                    || all.contains("3ds") || all.contains("2007")) {
                return ru ? "Середина 2000-х" : "Mid-2000s";
            }
            if (all.contains("grunge") || all.contains("90s") || all.contains("shoegaze") || all.contains("nirvana")
                    || all.contains("evangelion") || all.contains("vhs") || all.contains("twin peaks") || all.contains("walkman")) {
                return ru ? "Поздние 90-е" : "Late 1990s";
            }
            if (all.contains("synthwave") || all.contains("post-punk") || all.contains("vinyl") || all.contains("постпанк")) {
                return ru ? "Поздние 80-е / 90-е" : "Late 80s / 90s";
            }
            if (all.contains("tumblr") || all.contains("indie") || all.contains("arctic monkeys") || all.contains("fujifilm") || all.contains("lofi")) {
                return ru ? "2010-е · инди-эпоха" : "2010s Indie Era";
            }
            if (all.contains("dark academia") || all.contains("dostoevsky") || all.contains("достоевский") || all.contains("kafka")) {
                return ru ? "Вневременная классика" : "Timeless Classic";
            }
            return ru ? "2020-е · цифровой минимализм" : "2020s Digital Minimal";
        }

        /** Returns [title, subtitle, query1, accentHex, alt1, alt2, query2]. */
        private static String[] inferAesthetic(IosgramWrappedCore.SummaryInput in, boolean ru) {
            final String all = buildSignalBlob(in);
            if (all.contains("cybershot") || all.contains("digicam") || all.contains("y2k") || all.contains("nu-metal") || all.contains("deftones")) {
                return new String[]{
                    "Dark Y2K / Digicam",
                    ru ? "Вспышка цифровика, проводные наушники и полумрак нулевых" : "Digicam flash, wired headphones, and early-2000s dusk",
                    "dark y2k digicam flash photography moodboard",
                    "#9FB4C7", "Indietronica Lo-Fi", "Alt-Rock Tape",
                    "vintage cd player silver wired headphones aesthetic"
                };
            }
            if (all.contains("frutiger") || all.contains("ipod") || all.contains("aqua")) {
                return new String[]{
                    "Frutiger Aero",
                    ru ? "Чистое стекло, капли света и оптимизм ранних гаджетов" : "Glossy glass, bright droplets, and early-tech optimism",
                    "frutiger aero glossy glass sky minimal aesthetic",
                    "#5CE1E6", "Soft Minimalism", "Y2K Tech",
                    "translucent aqua glass sphere daylight photography"
                };
            }
            if (all.contains("dark academia") || all.contains("достоевский") || all.contains("кафка") || all.contains("tarkovsky") || all.contains("тарковский")) {
                return new String[]{
                    "Dark Academia",
                    ru ? "Тёплый свет лампы, бумага, дождь и долгие размышления" : "Warm lamplight, paper, rain, and slow reflections",
                    "dark academia vintage library rainy window aesthetic",
                    "#D4A373", "Analog Noir", "Quiet Cozy",
                    "antique open book warm coffee brass lamp film photo"
                };
            }
            if (all.contains("evangelion") || all.contains("ghibli") || all.contains("anime") || all.contains("lain") || all.contains("frieren")) {
                return new String[]{
                    "Cinematic Anime Dusk",
                    ru ? "Неоновые сумерки, провода на фоне неба и тихие кадры" : "Neon dusk, utility wires against pastel skies, quiet frames",
                    "tokyo dusk train station pastel sky 35mm film photography",
                    "#B497FF", "Soft Cyber", "Lo-Fi Night",
                    "rainy japanese convenience store night glowing aesthetic"
                };
            }
            if (all.contains("github") || all.contains("linux") || all.contains("thinkpad") || all.contains("chatgpt") || all.contains("code")) {
                return new String[]{
                    "Quiet Tech Minimal",
                    ru ? "Собранное рабочее место, мягкий свет и ясность деталей" : "Focused desk setup, soft light, and crisp details",
                    "minimalist modern desk setup soft daylight aluminum aesthetic",
                    "#7CC6FE", "Monochrome UI", "Night Coder",
                    "clean architectural concrete glass shadow photography"
                };
            }
            if (all.contains("fujifilm") || all.contains("kodak") || all.contains("analog") || all.contains("vinyl") || all.contains("coffee")) {
                return new String[]{
                    "Warm Analog Cozy",
                    ru ? "Плёночное зерно, утренний фильтр-кофе и спокойные прогулки" : "Film grain, morning pour-over coffee, and unhurried walks",
                    "warm 35mm film photography cozy cafe morning light",
                    "#E8A87C", "Slow Living", "Nordic Minimal",
                    "vintage film camera vinyl record sunlit wooden table"
                };
            }
            return new String[]{
                ru ? "Nordic Glass Minimal" : "Nordic Glass Minimal",
                ru ? "Чистый воздух, мягкий контраст и спокойная зимняя оптика" : "Crisp air, soft contrast, and calm winter optics",
                "nordic minimalist winter morning glass light aesthetic photography",
                "#82C6FF", "Quiet Modern", "Warm Editorial",
                "minimalist serene interior soft snow window light film"
            };
        }

        private static String buildSignalBlob(IosgramWrappedCore.SummaryInput in) {
            final StringBuilder sb = new StringBuilder();
            for (IosgramWrappedCore.CountItem c : in.entities) sb.append(c.label).append(' ');
            for (IosgramWrappedCore.CountItem c : in.topArtists) sb.append(c.label).append(' ');
            for (IosgramWrappedCore.CountItem c : in.topGenres) sb.append(c.label).append(' ');
            for (IosgramWrappedCore.CountItem c : in.domains) sb.append(c.label).append(' ');
            for (String k : in.globalTopics.keySet()) sb.append(k).append(' ');
            return sb.toString().toLowerCase(Locale.ROOT);
        }

        private static String eraQuery(String era) {
            final String low = era.toLowerCase(Locale.ROOT);
            if (low.contains("2000")) return "retro silver ipod classic wired earphones minimal photo";
            if (low.contains("90")) return "retro cassette tape walkman bedroom warm lamp photo";
            if (low.contains("80")) return "neon night city street rain reflections synthesizer";
            if (low.contains("2010")) return "rainy city street headphones indie autumn walk photo";
            if (low.contains("класс") || low.contains("classic")) return "moody cafe open book overcast rain window coffee";
            return "modern glass architecture sunlight blue sky minimal";
        }

        private static String topicQuery(String tid) {
            if ("tech_code".equals(tid) || "tech_devices".equals(tid)) return "minimalist laptop aluminum desk lamp workspace photo";
            if ("music_audio".equals(tid) || "music_sound".equals(tid)) return "vinyl record player spinning warm lamp evening room";
            if ("cinema_games".equals(tid)) return "dark cinema theater projector light beam seats";
            if ("photography".equals(tid) || "design_art".equals(tid)) return "compact silver 35mm camera wooden table sunlight";
            if ("travel_city".equals(tid) || "nature_auto".equals(tid)) return "scenic train window misty pine forest mountains";
            if ("food_coffee".equals(tid)) return "latte art ceramic espresso cup sunlit cafe table";
            if ("study_books".equals(tid)) return "stack of paperback books linen desk morning sunlight";
            if ("fashion_beauty".equals(tid)) return "minimalist streetwear trench coat neutral city street";
            if ("home_family".equals(tid)) return "cozy sunlit apartment warm evening lamp snow window";
            if ("psychology_mind".equals(tid)) return "peaceful rainy window cafe tea notebook reflection";
            return "peaceful urban sunset warm natural light window shadow";
        }

        private static String topTopicInQuarter(IosgramWrappedCore.SummaryInput in, int q, boolean ru) {
            final Map<String, Integer> sum = new LinkedHashMap<>();
            for (int m = q * 3; m < q * 3 + 3; m++) {
                final Map<String, Integer> mm = in.monthlyTopics.get(m);
                if (mm == null) continue;
                for (Map.Entry<String, Integer> e : mm.entrySet()) {
                    final Integer prev = sum.get(e.getKey());
                    sum.put(e.getKey(), (prev == null ? 0 : prev) + (e.getValue() != null ? e.getValue() : 0));
                }
            }
            final List<Map.Entry<String, Integer>> sorted = IosgramWrappedCore.SummaryBuilder.sortMapDesc(sum);
            return sorted.isEmpty() ? "" : IosgramWrappedCore.SummaryBuilder.topicTitleWithKeywords(sorted.get(0).getKey(), in, ru);
        }
    }

    private static String sanitizeHex(String hex, String def) {
        if (hex != null && HEX_RE.matcher(hex.trim()).matches()) {
            return hex.trim().toUpperCase(Locale.US);
        }
        return def;
    }

    private static String cleanBullet(String s) {
        if (s == null) return "";
        return s.replace('\u2022', '·').replace("\r", "").trim();
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1).trim() + "…";
    }
}
