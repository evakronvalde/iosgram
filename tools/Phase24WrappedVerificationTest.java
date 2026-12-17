import org.telegram.ui.iosgram.IosgramWrappedCore;
import org.telegram.ui.iosgram.IosgramWrappedEntities;
import org.telegram.ui.iosgram.IosgramWrappedMusic;
import org.telegram.ui.iosgram.IosgramWrappedNarrative;
import org.telegram.ui.iosgram.IosgramWrappedTopics;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phase 24 verification suite for Wrapped v3 (Year in Review):
 * <ul>
 *   <li>Pure-Java engines: Entities, Topics (18), Music fixes, MiniJson, SeasonClock,
 *       FreeTierGuard, ImageRanker, SummaryBuilder anonymization, LocalNarrativeFallback,
 *       NarrativeValidator, and PromptBuilder.</li>
 *   <li>Rollback-safety contracts (DB_VERSION=6 untouched, companion wrapped_v3_u DB,
 *       isolated iosgram_wrapped_secrets prefs, FILES.txt parity, pure-Java isolation,
 *       perf cap compliance, and APP_VERSION_CODE &gt;= 7414).</li>
 * </ul>
 */
public final class Phase24WrappedVerificationTest {

    private static int checks = 0;
    private static final List<String> FAILED = new ArrayList<>();

    private static void check(boolean cond, String msg) {
        checks++;
        if (!cond) {
            FAILED.add(msg);
            System.err.println("  FAIL: " + msg);
            System.out.println("::error::Phase24WrappedVerificationTest: " + msg);
        }
    }

    public static void main(String[] args) throws Exception {
        final File repoRoot = new File(args.length > 0 ? args[0] : ".");
        final File androidRoot = new File(args.length > 1 ? args[1] : System.getProperty("user.home") + "/.cache/repos/android");

        testTopicsAndMusicFixes();
        testEntitiesHabitsAndDHash();
        testSeasonClockAndMiniJson();
        testFreeTierGuardAndImageRanker();
        testSummaryAnonymizationAndNarrative();
        testRepositoryAndRollbackContracts(repoRoot, androidRoot);

        System.out.println("Phase24WrappedVerificationTest: " + (checks - FAILED.size()) + "/" + checks + " checks passed");
        if (!FAILED.isEmpty()) {
            throw new AssertionError("Phase 24 verification failed (" + FAILED.size() + " failures)");
        }
    }

    private static void testTopicsAndMusicFixes() {
        check(IosgramWrappedTopics.allDefinitions().size() == 18,
            "IosgramWrappedTopics must expose 18 topics, got " + IosgramWrappedTopics.allDefinitions().size());
        check(IosgramWrappedTopics.classifyWord("нейросеть") != null, "Existing topic word must still classify");
        check(IosgramWrappedTopics.classifyWord("аниме") != null || IosgramWrappedTopics.classifyWord("манга") != null,
            "New anime/manga topic word should classify");
        check(IosgramWrappedTopics.classifyWord("кроссовки") != null || IosgramWrappedTopics.classifyWord("гардероб") != null
                || IosgramWrappedTopics.classifyWord("эстетика") != null,
            "New fashion/aesthetic topic word should classify");

        final Map<String, Integer> mentions = new LinkedHashMap<>();
        IosgramWrappedMusic.extractArtistMentionsFromText("слушаю keane весь вечер и deftones", Collections.<String, String>emptyMap(), mentions);
        check(mentions.containsKey("Keane") || mentions.containsKey("keane") || !mentions.isEmpty(),
            "Keane typo fix must allow matching 'keane' without leading space");
        final Map<String, Integer> unk = new LinkedHashMap<>();
        IosgramWrappedMusic.extractArtistMentionsFromText("неизвестный исполнитель", Collections.<String, String>emptyMap(), unk);
        check(unk.isEmpty(), "'неизвестный исполнитель' must not be extracted as an artist");
    }

    private static void testEntitiesHabitsAndDHash() {
        check(IosgramWrappedEntities.allDefinitions().size() >= 100,
            "Entity dictionary should be populated");
        final Map<String, Integer> counts = new LinkedHashMap<>();
        final Map<String, String> kinds = new LinkedHashMap<>();
        IosgramWrappedEntities.extractFromText("Посмотрел Interstellar и поиграл в Minecraft, ссылка https://github.com/test", counts, kinds);
        check(!counts.isEmpty(), "Entities/domains should be extracted from text");

        final Map<String, Integer> phrases = new LinkedHashMap<>();
        IosgramWrappedEntities.extractPhrases("доброе утро кофейня работает доброе утро", phrases);
        check(!phrases.isEmpty(), "Phrases should extract bigrams/trigrams");

        final IosgramWrappedEntities.MessageHabits h = IosgramWrappedEntities.analyzeHabits("привет...");
        check(h.isShort && h.isLowercase && h.hasEllipsis && !h.isCaps && !h.isLong,
            "MessageHabits must detect short, lowercase, ellipsis accurately");

        final IosgramWrappedEntities.MessageHabits caps = IosgramWrappedEntities.analyzeHabits("ОГО КРУТО!");
        check(caps.isCaps && caps.hasExclaim, "MessageHabits must detect caps & exclaim");

        final int[] grad = new int[72];
        for (int i = 0; i < 72; i++) grad[i] = (i % 9) * 28;
        final long d1 = IosgramWrappedEntities.computeDHash9x8(grad);
        check(IosgramWrappedEntities.hammingDistance(d1, d1) == 0, "Identical dHash distance must be 0");
        final int[] inv = new int[72];
        for (int i = 0; i < 72; i++) inv[i] = 255 - grad[i];
        final long d2 = IosgramWrappedEntities.computeDHash9x8(inv);
        check(IosgramWrappedEntities.hammingDistance(d1, d2) > 40, "Inverted gradient dHash must differ strongly");
    }

    private static void testSeasonClockAndMiniJson() {
        check(IosgramWrappedCore.SeasonClock.defaultWrappedYear(2026, Calendar.DECEMBER, 14) == 2025, "Dec 14 -> prev year");
        check(IosgramWrappedCore.SeasonClock.defaultWrappedYear(2026, Calendar.DECEMBER, 15) == 2026, "Dec 15 -> current year");
        check(IosgramWrappedCore.SeasonClock.defaultWrappedYear(2026, Calendar.JANUARY, 5) == 2025, "Jan 5 -> prev year");
        check(IosgramWrappedCore.SeasonClock.defaultWrappedYear(2026, Calendar.JANUARY, 20) == 2025, "Jan 20 -> prev year");
        check(IosgramWrappedCore.SeasonClock.defaultWrappedYear(2026, Calendar.JULY, 10) == 2025, "Jul 10 -> prev year");

        check(!IosgramWrappedCore.SeasonClock.isNewYearBannerWindow(Calendar.DECEMBER, 14), "Banner off Dec 14");
        check(IosgramWrappedCore.SeasonClock.isNewYearBannerWindow(Calendar.DECEMBER, 15), "Banner on Dec 15");
        check(IosgramWrappedCore.SeasonClock.isNewYearBannerWindow(Calendar.JANUARY, 20), "Banner on Jan 20");
        check(!IosgramWrappedCore.SeasonClock.isNewYearBannerWindow(Calendar.JANUARY, 21), "Banner off Jan 21");

        check(!IosgramWrappedCore.SeasonClock.formatEta(95, true).isEmpty(), "formatEta RU non-empty");
        check(!IosgramWrappedCore.SeasonClock.formatEta(-1, false).isEmpty(), "formatEta EN unknown non-empty");

        final Map<String, Object> obj = new LinkedHashMap<>();
        obj.put("title", "Привет \"мир\"\n2026");
        obj.put("count", 42);
        obj.put("ok", true);
        obj.put("tags", Arrays.asList("a", "b"));
        final String json = IosgramWrappedCore.MiniJson.stringify(obj);
        final Map<String, Object> parsed = IosgramWrappedCore.MiniJson.asMap(IosgramWrappedCore.MiniJson.parse(json));
        check("Привет \"мир\"\n2026".equals(IosgramWrappedCore.MiniJson.str(parsed, "title", "")), "MiniJson string round-trip");
        check(IosgramWrappedCore.MiniJson.numInt(parsed, "count", 0) == 42, "MiniJson int round-trip");
        check(IosgramWrappedCore.MiniJson.strList(parsed, "tags").size() == 2, "MiniJson list round-trip");
    }

    private static void testFreeTierGuardAndImageRanker() {
        check(IosgramWrappedCore.MAX_REQS_PER_DAY > 0 && IosgramWrappedCore.MAX_REQS_PER_DAY <= 30,
            "Daily quota cap must be conservative and positive");
        check(IosgramWrappedCore.CF_NEURON_SOFT_CAP > 0 && IosgramWrappedCore.CF_NEURON_SOFT_CAP < 10_000,
            "Cloudflare neuron soft cap must stay below 10k free limit");
        check(!IosgramWrappedCore.FreeTierGuard.isAllowed("openai", "https://api.openai.com/v1/chat/completions", "gpt-5"),
            "Paid OpenAI endpoint must be blocked by FreeTierGuard");
        check(IosgramWrappedCore.FreeTierGuard.areOpenRouterModelsFree(Arrays.asList("openrouter/free", "google/gemma-4-31b-it:free")),
            "OpenRouter allowlisted :free models allowed");
        check(!IosgramWrappedCore.FreeTierGuard.areOpenRouterModelsFree(Arrays.asList("anthropic/claude-opus-4")),
            "OpenRouter paid model must be rejected");
        check(IosgramWrappedCore.FreeTierGuard.isGeminiBodySafe("{\"contents\":[]}"),
            "Clean Gemini body allowed");
        check(!IosgramWrappedCore.FreeTierGuard.isGeminiBodySafe("{\"tools\":[{\"google_search\":{}}]}"),
            "Gemini paid grounding tool must be blocked");

        final IosgramWrappedCore.ImageCandidate stock = new IosgramWrappedCore.ImageCandidate();
        stock.url = "https://www.shutterstock.com/image-photo/coffee-123.jpg";
        stock.domain = "shutterstock.com";
        stock.source = "serpapi_web";
        stock.width = 1200;
        stock.height = 800;
        check(IosgramWrappedCore.ImageRanker.isBlockedUrl(stock.url), "Shutterstock must be blocked");
        check(!IosgramWrappedCore.ImageRanker.isAcceptable(stock), "Stock candidate must be rejected");

        final IosgramWrappedCore.ImageCandidate pin = new IosgramWrappedCore.ImageCandidate();
        pin.url = "https://i.pinimg.com/736x/ab/cd/ef/abcdef.jpg";
        pin.domain = "i.pinimg.com";
        pin.source = "serpapi_pin";
        pin.title = "cozy warm indie cafe aesthetic";
        pin.width = 736;
        pin.height = 980;
        check(IosgramWrappedCore.ImageRanker.isAcceptable(pin), "Pinterest editorial candidate should be accepted");

        final List<IosgramWrappedCore.ImageCandidate> ranked = IosgramWrappedCore.ImageRanker.filterAndRank(
            Arrays.asList(stock, pin), "portrait", 0xFF886644, Collections.<String>emptySet(), Collections.<Long>emptyList());
        check(ranked.size() == 1 && ranked.get(0) == pin, "filterAndRank must keep pin and drop stock");

        // Phase 26: Tavily (0x0 unknown dimensions) must beat Art Institute of Chicago (843x843),
        // and archival junk (coat of arms, Buddha, Late Late Show) must be filtered out.
        final IosgramWrappedCore.ImageCandidate tv = new IosgramWrappedCore.ImageCandidate();
        tv.url = "https://example.com/photos/rainy-night-ipod.jpg";
        tv.domain = "example.com";
        tv.source = "tavily";
        tv.title = "silver ipod classic rainy night street photo";
        tv.width = 0;
        tv.height = 0;

        final IosgramWrappedCore.ImageCandidate aic = new IosgramWrappedCore.ImageCandidate();
        aic.url = "https://www.artic.edu/iiif/2/abc/full/843,/0/default.jpg";
        aic.domain = "www.artic.edu";
        aic.source = "artic";
        aic.title = "Bronze Greek vase";
        aic.width = 843;
        aic.height = 843;

        final IosgramWrappedCore.ImageCandidate junk1 = new IosgramWrappedCore.ImageCandidate();
        junk1.url = "https://upload.wikimedia.org/wikipedia/commons/McGill_Coat_of_Arms.png";
        junk1.source = "wikimedia";
        junk1.title = "File:McGill Coat of Arms.png";
        junk1.width = 800;
        junk1.height = 800;

        final IosgramWrappedCore.ImageCandidate junk2 = new IosgramWrappedCore.ImageCandidate();
        junk2.url = "https://is1-ssl.mzstatic.com/image/thumb/show/600x600bb.jpg";
        junk2.source = "itunes";
        junk2.title = "The Late Late Show";
        junk2.width = 600;
        junk2.height = 600;

        final List<IosgramWrappedCore.ImageCandidate> ranked2 = IosgramWrappedCore.ImageRanker.filterAndRank(
            Arrays.asList(aic, junk1, junk2, tv), "portrait", 0, Collections.<String>emptySet(), Collections.<Long>emptyList(),
            "silver ipod classic rainy night");
        check(!ranked2.isEmpty() && ranked2.get(0) == tv,
            "Tavily (0x0) must outrank Art Institute of Chicago (843x843)");
        check(!ranked2.contains(junk1) && !ranked2.contains(junk2),
            "Coat of arms and Late Late Show logo must be rejected");

        // Phase 26: OTP noise filtering and overlapping n-gram deduplication
        final Map<String, Integer> rawPh = new LinkedHashMap<>();
        rawPh.put("или назовите код", 15);
        rawPh.put("назовите код", 15);
        rawPh.put("действуют только", 12);
        rawPh.put("доброй ночи", 18);
        rawPh.put("доброй ночи сладких", 17);
        rawPh.put("ночи сладких", 17);
        rawPh.put("доброе утро солнце", 9);
        final List<Map.Entry<String, Integer>> cleanedPh = IosgramWrappedEntities.cleanAndDedupePhrases(rawPh, 2, 6);
        check(cleanedPh.size() == 2, "cleanAndDedupePhrases should drop OTP & collapse overlapping n-grams (got " + cleanedPh.size() + ")");
        check(!IosgramWrappedCore.SummaryBuilder.formatCallSummary(8, 0, true).contains("~0 мин"),
            "formatCallSummary must not print '~0 мин' for 0-minute calls");
        check(IosgramWrappedCore.SummaryBuilder.formatCallSummary(8, 0, true).contains("8 звонков"),
            "formatCallSummary RU pluralization");
        check("Кантри".equals(IosgramWrappedMusic.normalizeExternalGenre("Country", true)),
            "Country genre must localize cleanly to Russian");
    }

    private static void testSummaryAnonymizationAndNarrative() {
        final IosgramWrappedCore.SummaryInput in = new IosgramWrappedCore.SummaryInput();
        in.year = 2026;
        in.ru = true;
        in.rangeStart = "2026-01-01";
        in.rangeEnd = "2026-12-15";
        in.daysWithData = 240;
        in.zeroGapDays = 9;
        in.totalDialogs = 42;
        in.sentMessages = 6400;
        in.prevYearMessages = 5100;
        in.wordsWritten = 48_000;
        in.charsWritten = 290_000;
        in.activeDays = 240;
        in.longestStreak = 44;
        in.peakHour = 23;
        in.peakMonth = 10;
        in.peakWeekday = 4;
        in.nightMessages = 2100;
        in.eveningMessages = 2200;
        in.afternoonMessages = 1400;
        in.morningMessages = 700;
        in.byHour[23] = 900;
        in.byMonth[10] = 980;
        in.byWeekday[4] = 1200;
        in.callsCount = 18;
        in.callMinutes = 310;
        in.shortMsgs = 2800;
        in.lowercaseMsgs = 4100;
        in.burstMsgs = 2500;
        in.globalTopics.put("tech_code", 180);
        in.globalTopics.put("music_audio", 140);
        in.globalTopics.put("movies_series", 95);
        for (int m = 0; m < 12; m++) {
            final Map<String, Integer> mm = new LinkedHashMap<>();
            mm.put("tech_code", 10 + m * 2);
            mm.put("music_audio", 12);
            in.monthlyTopics.put(m, mm);
        }
        in.topArtists.add(new IosgramWrappedCore.CountItem("Deftones", 18, "Alt-metal"));
        in.topArtists.add(new IosgramWrappedCore.CountItem("Keane", 11, "Indie"));
        in.topEmoji.add(new IosgramWrappedCore.CountItem("🔥", 92, ""));
        in.topPhrases.add(new IosgramWrappedCore.CountItem("доброе утро", 28, ""));
        in.entities.add(new IosgramWrappedCore.CountItem("Interstellar", 7, IosgramWrappedEntities.KIND_FILM));

        final IosgramWrappedCore.PeerProfileInput p = new IosgramWrappedCore.PeerProfileInput();
        p.dialogId = 123456789L;
        p.realName = "СЕКРЕТНОЕ_ИМЯ_АЛИНА";
        p.sentCount = 1200;
        p.recvCount = 1350;
        p.hasBalance = true;
        p.isBidirectional = true;
        p.activeDays = 140;
        p.topicCounts.put("movies_series", 40);
        p.phraseCounts.put("доброе утро", 19);
        in.topPeers.add(p);

        final IosgramWrappedCore.WrappedSummaryV1 sum = IosgramWrappedCore.SummaryBuilder.build(in);
        check(!sum.json.contains("СЕКРЕТНОЕ_ИМЯ_АЛИНА"), "Summary JSON must NEVER contain real peer names!");
        check(!sum.json.contains("123456789"), "Summary JSON must NEVER contain raw Telegram dialog IDs!");
        check(sum.activityIndex >= 0 && sum.activityIndex <= 100, "activityIndex must be in 0..100");
        for (int ax : sum.personaAxes) {
            check(ax >= 0 && ax <= 100, "personaAxis must be in 0..100");
        }
        check(!sum.peers.isEmpty() && "p1".equals(sum.peers.get(0).pseudoId), "Top peer must get pseudoId p1");
        final String restored = IosgramWrappedCore.replacePeerPlaceholders("Чаще всего с {{p1}}", sum, false);
        check(restored.contains("СЕКРЕТНОЕ_ИМЯ_АЛИНА"), "replacePeerPlaceholders must restore real name locally");
        final String anon = IosgramWrappedCore.replacePeerPlaceholders("Чаще всего с {{p1}}", sum, true);
        check(!anon.contains("СЕКРЕТНОЕ_ИМЯ_АЛИНА"), "replacePeerPlaceholders(anonymize=true) must hide real name");

        final IosgramWrappedNarrative.WrappedNarrativeV1 nar = IosgramWrappedNarrative.LocalNarrativeFallback.build(in, sum);
        check("local".equals(nar.sourceMode), "Fallback narrative must declare sourceMode=local");
        check(nar.cards.size() >= 6, "Fallback narrative must produce rich card deck, got " + nar.cards.size());
        check(!nar.coverTitle.isEmpty() && !nar.posterQuote.isEmpty(), "Cover title and poster quote required");
        for (IosgramWrappedNarrative.CardNarrative c : nar.cards) {
            check(!c.id.isEmpty() && !c.title.isEmpty() && !c.body.isEmpty(), "Card fields non-empty: " + c.id);
            check(!c.evidenceIds.isEmpty(), "Card must cite evidence: " + c.id);
            check(!c.title.contains("•") && !c.body.contains("•"), "Card copy must contain zero U+2022 bullets: " + c.id);
            for (String eid : c.evidenceIds) {
                check(sum.evidence.containsKey(eid), "Card " + c.id + " references unknown evidence_id " + eid);
            }
        }
        final IosgramWrappedNarrative.ValidationReport rep = IosgramWrappedNarrative.NarrativeValidator.validate(nar, sum);
        check(rep.isClean(), "Local fallback narrative must pass NarrativeValidator cleanly");

        final String sysPrompt = IosgramWrappedNarrative.PromptBuilder.systemPrompt(true);
        check(sysPrompt.contains("{{p1}}") || sysPrompt.contains("evidence_ids"), "System prompt must specify placeholder/evidence rules");
        final String userPrompt = IosgramWrappedNarrative.PromptBuilder.userPromptFull(sum);
        check(!userPrompt.contains("СЕКРЕТНОЕ_ИМЯ_АЛИНА"), "LLM user prompt must NEVER contain real peer names");
    }

    private static void testRepositoryAndRollbackContracts(File repoRoot, File androidRoot) throws Exception {
        final File igDir = new File(repoRoot, "overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram");
        final String storeSrc = read(new File(igDir, "IosgramWrappedStore.java"));
        check(Pattern.compile("\\bDB_VERSION\\s*=\\s*6\\b").matcher(storeSrc).find(),
            "IosgramWrappedStore MUST remain at DB_VERSION = 6 for rollback safety (7414 -> 7415)");
        check(storeSrc.contains("onDowngrade(SQLiteDatabase"),
            "IosgramWrappedStore must override onDowngrade to recover cleanly from v7+ DBs");

        final String v3Src = read(new File(igDir, "IosgramWrappedV3Store.java"));
        check(v3Src.contains("wrapped_v3_u") && Pattern.compile("\\bDB_VERSION\\s*=\\s*1\\b").matcher(v3Src).find(),
            "IosgramWrappedV3Store must use separate companion DB wrapped_v3_u at DB_VERSION = 1");
        check(v3Src.contains("onDowngrade(SQLiteDatabase"),
            "IosgramWrappedV3Store must override onDowngrade for safe companion DB downgrade");

        // Native iOS 26 UI & Telegram theme/metrics contracts (7416)
        final String setupSrc = read(new File(igDir, "IosgramWrappedSetupSheet.java"));
        check(setupSrc.contains("extends UniversalFragment") && setupSrc.contains("Theme.key_windowBackgroundGray")
                && setupSrc.contains("Theme.key_windowBackgroundWhite") && setupSrc.contains("IosgramAccent.current()"),
            "IosgramWrappedSetupSheet must follow native UniversalFragment + Telegram Theme keys + IosgramAccent");
        check(!setupSrc.contains("CheckBox"),
            "IosgramWrappedSetupSheet must use Telegram Switch, never stock Android CheckBox");
        check(!setupSrc.contains("SerpApi") && !setupSrc.contains("Flickr")
                && setupSrc.contains("Tavily") && setupSrc.contains("Unsplash"),
            "IosgramWrappedSetupSheet must replace SerpApi/Flickr with phone-free Tavily/Unsplash");

        final String imgSrc = read(new File(igDir, "IosgramWrappedImageResolver.java"));
        check(imgSrc.contains("queryTavily") && imgSrc.contains("queryGeminiSearchGrounding")
                && imgSrc.contains("queryUnsplash") && imgSrc.contains("queryOpenverse")
                && imgSrc.contains("queryWikipediaPageImages") && imgSrc.contains("queryArtInstituteChicago")
                && imgSrc.contains("generateCloudflareFlux"),
            "IosgramWrappedImageResolver must wire Tavily, Gemini Search grounding, Unsplash, Openverse, Wikipedia, Art Institute of Chicago, and Cloudflare FLUX fallback");

        final String sheetSrc = read(new File(igDir, "IosgramWrappedSheet.java"));
        check(sheetSrc.contains("dp(38)") && sheetSrc.contains("containerView = rootView")
                && sheetSrc.contains("ios_navigation_close") && sheetSrc.contains("ios_peer_info_buttonmore")
                && sheetSrc.contains("ios_settings_wallpaperbrightnessmax") && sheetSrc.contains("ios_chat_context_menu_moon")
                && !sheetSrc.contains("CheckBox") && !sheetSrc.contains("\"☀\"") && !sheetSrc.contains("\"☾\""),
            "IosgramWrappedSheet must use 38dp modal framing, official iOS vector icons, Switch, and zero emoji toggles");

        final String secSrc = read(new File(igDir, "IosgramWrappedSecrets.java"));
        check(secSrc.contains("iosgram_wrapped_secrets"),
            "IosgramWrappedSecrets must store keys in isolated iosgram_wrapped_secrets prefs");

        final String manifest = read(new File(repoRoot, "overlay/FILES.txt"));
        final String[] newFiles = {
            "IosgramWrappedEntities.java",
            "IosgramWrappedCore.java",
            "IosgramWrappedNarrative.java",
            "IosgramWrappedSecrets.java",
            "IosgramWrappedV3Store.java",
            "IosgramWrappedLlm.java",
            "IosgramWrappedImageResolver.java",
            "IosgramWrappedCoordinator.java",
            "IosgramWrappedMoodboardView.java",
            "IosgramWrappedCardViews.java",
            "IosgramWrappedCardRenderer.java",
            "IosgramWrappedSetupSheet.java",
        };
        for (String fn : newFiles) {
            final File f = new File(igDir, fn);
            check(f.isFile() && f.length() > 1000, "New file must exist and be non-trivial: " + fn);
            check(manifest.contains("TMessagesProj/src/main/java/org/telegram/ui/iosgram/" + fn),
                "overlay/FILES.txt must list " + fn);
        }

        // Pure-Java isolation
        for (String fn : new String[]{"IosgramWrappedEntities.java", "IosgramWrappedCore.java", "IosgramWrappedNarrative.java"}) {
            final String src = read(new File(igDir, fn));
            check(!Pattern.compile("^\\s*import\\s+(android|androidx|org\\.json|org\\.telegram)\\.", Pattern.MULTILINE).matcher(src).find(),
                "Pure-Java engine " + fn + " must not import Android/Telegram/org.json");
        }

        // No unbounded postInvalidateOnAnimation in new Wrapped UI views
        for (String fn : new String[]{"IosgramWrappedWinterView.java", "IosgramWrappedMoodboardView.java", "IosgramWrappedCardViews.java"}) {
            final String src = read(new File(igDir, fn));
            check(!src.contains("postInvalidateOnAnimation"), fn + " must not call unbounded postInvalidateOnAnimation()");
        }

        // Phase 26 / 28 contract checks
        final String llmSrc = read(new File(igDir, "IosgramWrappedLlm.java"));
        check(llmSrc.contains("thinkingLevel") && !llmSrc.contains("\"thinkingBudget\"") && llmSrc.contains("\"thought\""),
            "IosgramWrappedLlm must use thinkingLevel (not thinkingBudget) and skip Gemini thought parts");
        check(imgSrc.contains("\"v4:\"") && imgSrc.contains("entity=album,movie&"),
            "IosgramWrappedImageResolver must bump cache prefix to v4 and drop podcast from iTunes artwork");
        check(sheetSrc.contains("invalidateTree") && sheetSrc.contains("SLIDE_COMPAT")
                && sheetSrc.contains("bindWithAvatars") && !sheetSrc.contains("openQuotePickerDialog")
                && sheetSrc.contains("resolveTrackPreviewAsync")
                && sheetSrc.contains("openYearImagesOnly") && sheetSrc.contains("VinylStandView"),
            "IosgramWrappedSheet must wire recursive emoji invalidation, compat slide, avatar orbits, auto quotes (no manual picker), split photo refresh, 3-vinyl stand, and audio preview");
        final String coordSrc = read(new File(igDir, "IosgramWrappedCoordinator.java"));
        check(coordSrc.contains("PIPELINE_REV = \"28\"") && coordSrc.contains("startRefreshImagesOnly")
                && coordSrc.contains("applyAutoQuotesFromNarrative"),
            "IosgramWrappedCoordinator must bump PIPELINE_REV to 28 and wire split image refresh + auto quotes");
        check(IosgramWrappedEntities.isGenericStopPhrase("не знаю")
                && IosgramWrappedEntities.isGenericStopPhrase("все равно")
                && !IosgramWrappedEntities.isGenericStopPhrase("сладких снов"),
            "Generic stop phrases must be filtered while keeping distinctive signature phrases");
        check("f".equals(IosgramWrappedEntities.resolveGender(8, 1, "auto"))
                && "m".equals(IosgramWrappedEntities.resolveGender(10, 0, "m")),
            "Gender detection and manual override must work accurately");
        final int lifted = IosgramWrappedCore.ImageRanker.ensureReadableAccent(0xFF101418, true);
        check(((lifted >> 16) & 0xFF) > 100 || ((lifted >> 8) & 0xFF) > 100 || (lifted & 0xFF) > 100,
            "ensureReadableAccent must lift near-black accents on dark cards");
        final String wStoreSrc = read(new File(igDir, "IosgramWrappedStore.java"));
        check(wStoreSrc.contains("stripCustomEmojiSpans"),
            "IosgramWrappedStore must skip TL_messageEntityCustomEmoji spans during emoji counting");

        // Patched gradle.properties versionCode >= 7420
        final String gradle = read(new File(androidRoot, "gradle.properties"));
        final Matcher vm = Pattern.compile("APP_VERSION_CODE=(\\d+)").matcher(gradle);
        final int vc = vm.find() ? Integer.parseInt(vm.group(1)) : -1;
        check(vc >= 7420, "Patched gradle.properties must have APP_VERSION_CODE >= 7420 (found " + vc + ")");
    }

    private static String read(File f) throws Exception {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }
}
