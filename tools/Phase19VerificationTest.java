import org.telegram.ui.iosgram.IosgramWrappedEngine;
import org.telegram.ui.iosgram.IosgramWrappedMusic;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automated JVM regression & invariant test suite for Phase 19 (APP_VERSION_CODE=7408):
 *  1) Native SkFont::getMetrics SIGSEGV fix: Theme.createCommonMessageResources() copy-on-write
 *     TextPaint publication + (fontSize, density, serif) fast-path + IosFonts redundant native
 *     mutation short-circuits.
 *  2) WARP manual endpoint selector (40 built-in Cloudflare endpoints) + Regstar2 native lock &
 *     route gating invariants in IosgramWsProxy / IosgramWsProxyWatchdog / IosgramWsProxyActivity.
 *  3) Rich Music Analytics: band/artist mention extraction (Latin + Cyrillic aliases + multi-word
 *     bands), retroactive daily_words scan, split Profile/Liked vs Shared-in-Chats vs Player
 *     categories, and genre resolution (IosgramWrappedMusic).
 *  4) Specific, non-generic personal predictions referencing concrete bands, genres, peak hour,
 *     streak, top person, voice notes, and words (IosgramWrappedEngine).
 *  5) UI & Palette invariants: strict 8-digit ARGB opacity on textSecondary/textMuted (fixing
 *     invisible labels in dark mode), BaseFragmentSimpleGlass + 3D Winter View integration, and
 *     zero bullet-dot clutter.
 */
public final class Phase19VerificationTest {

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError("FAILED: " + msg);
        }
    }

    private static void testArtistMentionAndGenreExtraction() {
        final Map<String, Integer> mentions = new HashMap<>();
        for (int i = 0; i < 35; i++) {
            IosgramWrappedMusic.extractArtistMentionsFromText("всю ночь слушаю Deftones на репите", null, mentions);
        }
        IosgramWrappedMusic.extractArtistMentionsFromText("дефтонс и корн просто разрыв, ещё slipknot!", null, mentions);
        IosgramWrappedMusic.extractArtistMentionsFromText("сегодня под дефтонс, radiohead и три дня дождя", null, mentions);
        IosgramWrappedMusic.extractArtistMentionsFromText("включила bring me the horizon и молчат дома, потом кишлак", null, mentions);

        check(mentions.getOrDefault("Deftones", 0) == 37,
            "Deftones Latin + Cyrillic mentions should total 37, got " + mentions.get("Deftones"));
        check(mentions.getOrDefault("Korn", 0) == 1, "Korn Cyrillic alias should map to Korn");
        check(mentions.getOrDefault("Slipknot", 0) == 1, "Slipknot should be extracted");
        check(mentions.getOrDefault("Radiohead", 0) == 1, "Radiohead should be extracted");
        check(mentions.getOrDefault("Три дня дождя", 0) == 1, "Multi-word band Три дня дождя should be extracted");
        check(mentions.getOrDefault("Bring Me The Horizon", 0) == 1, "Multi-word band BMTH should be extracted");
        check(mentions.getOrDefault("Molchat Doma", 0) == 1, "Multi-word band молчат дома should map to Molchat Doma");
        check(mentions.getOrDefault("Кишлак", 0) == 1, "Кишлак should be extracted");

        // Retroactive word-table scan should backfill single-word bands without inflating lower counts
        final Map<String, Integer> wordTable = new HashMap<>();
        wordTable.put("deftones", 20); // lower than 37 -> must keep 37!
        wordTable.put("metallica", 9);
        wordTable.put("земфира", 6);
        wordTable.put("привет", 500); // ordinary word -> must NOT match any artist!
        IosgramWrappedMusic.mergeArtistMentionsFromWordTable(wordTable, null, mentions);

        check(mentions.get("Deftones") == 37, "Existing higher artist mention must remain 37");
        check(mentions.getOrDefault("Metallica", 0) == 9, "Metallica should backfill from daily_words");
        check(mentions.getOrDefault("Земфира", 0) == 6, "Земфира should backfill from daily_words");
        check(!mentions.containsKey("привет"), "Ordinary words must never match artists");

        // Genre lookup (catalog + external cache)
        final String defGenreRu = IosgramWrappedMusic.inferGenreForArtist("Deftones", "", null, true);
        final String defGenreEn = IosgramWrappedMusic.inferGenreForArtist("Deftones", "", null, false);
        check(!defGenreRu.isEmpty() && defGenreRu.toLowerCase(java.util.Locale.ROOT).contains("метал"),
            "Deftones RU genre should indicate alt/nu-metal, got: " + defGenreRu);
        check(!defGenreEn.isEmpty() && defGenreEn.toLowerCase(java.util.Locale.ROOT).contains("metal"),
            "Deftones EN genre should indicate alt/nu-metal, got: " + defGenreEn);

        final Map<String, String> iTunesCache = Collections.singletonMap(
            IosgramWrappedMusic.normalizeArtistKey("ObscureBand"), "Shoegaze");
        final String cachedGenre = IosgramWrappedMusic.inferGenreForArtist("ObscureBand", "", iTunesCache, true);
        check(cachedGenre.contains("Шугейз"),
            "External iTunes genre cache should localize Shoegaze -> Шугейз и пост-панк, got: " + cachedGenre);
    }

    private static void testSplitMusicCategoriesAndMentionsOnlyRecap() {
        final Map<String, Integer> mentions = new HashMap<>();
        mentions.put("Deftones", 37);
        mentions.put("Korn", 14);

        final List<IosgramWrappedMusic.RawMusicEvent> events = Arrays.asList(
            new IosgramWrappedMusic.RawMusicEvent(
                1001L, "Be Quiet and Drive (Far Away)", "Deftones", "", 299,
                IosgramWrappedMusic.SOURCE_PROFILE_MUSIC, 1, -1),
            new IosgramWrappedMusic.RawMusicEvent(
                1002L, "Jigsaw Falling Into Place", "Radiohead", "", 249,
                IosgramWrappedMusic.SOURCE_LIKED_TRACK, 1, -1),
            new IosgramWrappedMusic.RawMusicEvent(
                1003L, "Freak On a Leash", "Korn", "", 255,
                IosgramWrappedMusic.SOURCE_CHAT_AUDIO, 4, 5),
            new IosgramWrappedMusic.RawMusicEvent(
                1004L, "Duality", "Slipknot", "", 252,
                IosgramWrappedMusic.SOURCE_PLAYER_LISTEN, 8, 9)
        );

        final IosgramWrappedMusic.MusicYearSummary sum = IosgramWrappedMusic.buildSummary(
            events, false, mentions, Collections.emptyMap(), true);

        check(sum.hasAnyMusic(), "Music summary must be non-empty");
        check(sum.profileAndLikedTracks.size() == 2, "Profile & Liked list must contain exactly 2 tracks");
        check(sum.sharedChatTracks.size() == 1 && sum.sharedChatTracks.get(0).artist.equals("Korn"),
            "Shared chat tracks must be strictly separated from profile/liked tracks");
        check(sum.playerTracks.size() == 1 && sum.playerTracks.get(0).artist.equals("Slipknot"),
            "Player tracks must be separated");
        check(sum.mentionedArtists.size() == 2 && sum.mentionedArtists.get(0).artist.equals("Deftones")
            && sum.mentionedArtists.get(0).mentionCount == 37,
            "Mentioned artists must rank Deftones #1 with 37 mentions");
        check("37 упоминаний".equals(sum.mentionedArtists.get(0).countLabel(true)),
            "Russian pluralization for 37 mentions must be '37 упоминаний'");
        check(!sum.topGenres.isEmpty(), "Top genres must be populated from catalog + mentions");

        // Even if user has ZERO audio files, band mentions in messages alone unlock the Music card!
        final IosgramWrappedMusic.MusicYearSummary mentionsOnly = IosgramWrappedMusic.buildSummary(
            Collections.<IosgramWrappedMusic.RawMusicEvent>emptyList(), false, mentions, Collections.emptyMap(), true);
        check(mentionsOnly.hasAnyMusic(), "Mentions alone must activate MusicYearSummary");
        check(!mentionsOnly.topGenres.isEmpty(), "Mentions alone must populate genre breakdown");
    }

    private static void testSpecificPersonalPredictions() {
        final Map<String, Integer> mentions = new HashMap<>();
        mentions.put("Deftones", 37);
        mentions.put("Korn", 18);
        final IosgramWrappedMusic.MusicYearSummary mus = IosgramWrappedMusic.buildSummary(
            Collections.singletonList(new IosgramWrappedMusic.RawMusicEvent(
                2001L, "Change (In the House of Flies)", "Deftones", "", 300,
                IosgramWrappedMusic.SOURCE_PROFILE_MUSIC, 1, -1)),
            false, mentions, Collections.emptyMap(), true);

        final IosgramWrappedEngine.SnapshotInput st = new IosgramWrappedEngine.SnapshotInput();
        st.year = 2026;
        st.ru = true;
        st.sentMessages = 4200;
        st.activeDays = 210;
        st.longestStreak = 44;
        st.peakHour = 1;
        st.nightMessages = 1350;
        st.h1Messages = 1600;
        st.h2Messages = 2600;
        st.voiceCount = 55;
        st.roundCount = 22;
        st.voiceSeconds = 55 * 38;
        st.peakMonth = 10; // November
        st.longestMsgChars = 1480;
        st.topPeople.add(new IosgramWrappedEngine.NamedCount("Алина Морозова", 980));
        st.topWords.add(new IosgramWrappedEngine.NamedCount("кайф", 92));
        st.topEmoji.add(new IosgramWrappedEngine.NamedCount("🖤", 140));
        st.music = mus;

        final IosgramWrappedEngine.ForecastBundle fb = IosgramWrappedEngine.buildForecast(st);
        check(fb.nextYear == 2027, "Forecast target year should be 2027");
        check(fb.grounded.size() >= 4, "Should produce 4 specific grounded forecasts, got " + fb.grounded.size());

        final String allText = fb.grounded.get(0).prediction + " " + fb.grounded.get(0).rationale
            + " | " + fb.grounded.get(1).prediction + " | " + fb.grounded.get(2).prediction
            + " | " + fb.grounded.get(3).prediction;
        check(allText.contains("Deftones") && allText.contains("Korn"),
            "Music forecast must explicitly name user's bands Deftones and Korn: " + allText);
        check(allText.contains("01:00"), "Chronotype forecast must name user's exact 01:00 peak hour");
        check(allText.contains("Алина"), "Circle forecast must name user's #1 contact");
        check(!allText.contains("Основано на данных:"), "Robotic 'Основано на данных:' prefix must be gone");
        check(fb.playful.size() >= 3 && fb.playful.stream().anyMatch(p -> p.title.contains("кайф")),
            "Micro-predictions must reference user's actual #1 word 'кайф'");
    }

    private static void testSourceInvariants(File repoRoot, File androidRoot) throws Exception {
        // 1. Verify 40 distinct valid WARP endpoints in IosgramWsProxy.java
        final String wsProxySrc = new String(Files.readAllBytes(new File(repoRoot,
            "overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramWsProxy.java").toPath()),
            StandardCharsets.UTF_8);
        final Matcher m = Pattern.compile("\"((?:(?:162\\.159\\.19[235]|188\\.114\\.9[6789])\\.\\d{1,3}|\\[2606:4700:[^\\]]+\\]|engage\\.cloudflareclient\\.com):\\d{2,5})\"")
            .matcher(wsProxySrc);
        final Set<String> endpoints = new LinkedHashSet<>();
        while (m.find()) {
            endpoints.add(m.group(1));
        }
        check(endpoints.size() >= 40,
            "IosgramWsProxy must contain >= 40 distinct Cloudflare WARP endpoints, found " + endpoints.size());
        check(wsProxySrc.contains("synchronized (WARP_NATIVE_LOCK)") && wsProxySrc.contains("probeWarpConfirmedLocked"),
            "IosgramWsProxy must guard native AWG/WARP calls under WARP_NATIVE_LOCK and 2-pass probe");

        // 2. Verify IosgramWrappedSheet has opaque 8-digit ARGB colors & zero '•' bullets
        final String sheetSrc = new String(Files.readAllBytes(new File(repoRoot,
            "overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramWrappedSheet.java").toPath()),
            StandardCharsets.UTF_8);
        check(!sheetSrc.contains("0xD1DCE6") && !sheetSrc.contains("0x94A8BA"),
            "6-digit transparent hex colors 0xD1DCE6 / 0x94A8BA must never appear in IosgramWrappedSheet");
        check(sheetSrc.contains("0xFFD4E0EC") && sheetSrc.contains("0xFF98ADC0"),
            "IosgramWrappedSheet must use opaque 0xFF textSecondary & textMuted colors");
        check(sheetSrc.contains("BaseFragmentSimpleGlass") && sheetSrc.contains("IosLiquidPillDrawable"),
            "IosgramWrappedSheet must wire BaseFragmentSimpleGlass GPU frosted blur + IosLiquidPillDrawable");
        check(!sheetSrc.contains("•"), "IosgramWrappedSheet must contain zero '•' bullet clutter");

        // 3. Verify Theme.java SkFont::getMetrics crash fix & APP_VERSION_CODE=7408 in applied Android tree
        final String themeSrc = new String(Files.readAllBytes(new File(androidRoot,
            "TMessagesProj/src/main/java/org/telegram/ui/ActionBar/Theme.java").toPath()),
            StandardCharsets.UTF_8);
        check(themeSrc.contains("iosgramLastMsgFontSize == wantFontSize")
            && themeSrc.contains("cloneOrCreateTextPaint(chat_msgTextPaint"),
            "Patched Theme.java must have fast-path guard and cloneOrCreateTextPaint copy-on-write publication");

        final String gradleProps = new String(Files.readAllBytes(new File(androidRoot,
            "gradle.properties").toPath()), StandardCharsets.UTF_8);
        check(gradleProps.contains("APP_VERSION_CODE=7412"),
            "Patched gradle.properties must have APP_VERSION_CODE=7412");

        // 4. Phase 20 invariants: live context-menu backdrop blur, circular buttons, pill width, headers & thermal
        check(sheetSrc.contains("this.glassEngine.setRoot(rootView)")
            && sheetSrc.contains("liveFrostedFactory")
            && sheetSrc.contains("secRow.setBaselineAligned(false)"),
            "IosgramWrappedSheet must wire glassEngine.setRoot(rootView), liveFrostedFactory, and secRow.setBaselineAligned(false)");

        final String stvSrc = new String(Files.readAllBytes(new File(androidRoot,
            "TMessagesProj/src/main/java/org/telegram/ui/ActionBar/SimpleTextView.java").toPath()),
            StandardCharsets.UTF_8);
        check(stvSrc.contains("who == replacedDrawable")
            && stvSrc.contains("replacedDrawable.getIntrinsicWidth() + drawablePadding"),
            "SimpleTextView must verify replacedDrawable and include prepended replacedDrawable width in getExactWidthIncludeDrawables");

        final String hdrSrc = new String(Files.readAllBytes(new File(androidRoot,
            "TMessagesProj/src/main/java/org/telegram/ui/Cells/HeaderCell.java").toPath()),
            StandardCharsets.UTF_8);
        check(hdrSrc.contains("textView.setAllCaps(true)") && hdrSrc.contains("outerUpper"),
            "HeaderCell must keep outer iOS section headers uppercase regardless of Lapslock");

        // 5. Phase 21 invariants: Photo/Crop/Filter/Paint dynamic accent parity + Fun Facts + ArtLoader
        for (String rel : new String[]{
            "TMessagesProj/src/main/java/org/telegram/ui/Components/PickerBottomLayoutViewer.java",
            "TMessagesProj/src/main/java/org/telegram/ui/Components/Crop/CropRotationWheel.java",
            "TMessagesProj/src/main/java/org/telegram/ui/Components/PhotoFilterView.java",
            "TMessagesProj/src/main/java/org/telegram/ui/Components/Paint/Views/LPhotoPaintView.java",
            "TMessagesProj/src/main/java/org/telegram/ui/Stories/DarkThemeResourceProvider.java",
            "TMessagesProj/src/main/java/org/telegram/ui/Stories/recorder/CropEditor.java",
            "TMessagesProj/src/main/java/org/telegram/ui/Stories/recorder/CropInlineEditor.java",
            "TMessagesProj/src/main/java/org/telegram/ui/Stories/recorder/PreviewButtons.java"
        }) {
            final String src = new String(Files.readAllBytes(new File(androidRoot, rel).toPath()), StandardCharsets.UTF_8);
            check(src.contains("IosgramAccent.current()"), rel + " must inherit IosgramAccent.current()");
            check(!src.contains("0xFF0088FF") && !src.contains("0xff51bdf3") && !src.contains("0xff199cff"),
                rel + " must not contain hardcoded blue 0xFF0088FF / 0xff51bdf3 / 0xff199cff");
        }
        check(sheetSrc.contains("buildStep6FunFacts")
            && sheetSrc.contains("7 / 8  Факты")
            && sheetSrc.contains("IosgramWrappedArtLoader.makeArtistAvatar")
            && sheetSrc.contains("IosgramWrappedArtLoader.makeTrackCover")
            && sheetSrc.contains("makeEmojiMedallion")
            && sheetSrc.contains("addStackedKeyValue")
            && sheetSrc.contains("shortCountLabel"),
            "IosgramWrappedSheet must wire Step 7 Fun Facts, Artist Avatars, Track Covers, Stacked Season Rows, and Short Count Labels");

        final String filterTabsSrc = new String(Files.readAllBytes(
            new File(androidRoot, "TMessagesProj/src/main/java/org/telegram/ui/Components/FilterTabsView.java").toPath()), StandardCharsets.UTF_8);
        check(filterTabsSrc.contains("tabsBandHeight = getPaddingTop() + dp(TABS_HEIGHT_DP) + getPaddingBottom()")
            && filterTabsSrc.contains("AndroidUtilities.lerp(l, 0f, unreadOnlyBannerProgress)"),
            "FilterTabsView must lock selectorDrawable vertically to tabsBandHeight and morph capsule inset when UnreadOnlyBanner opens");

        final String msgCtrlSrc = new String(Files.readAllBytes(
            new File(androidRoot, "TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java").toPath()), StandardCharsets.UTF_8);
        check(msgCtrlSrc.contains("d.unread_reactions_count > 0 || d.unread_poll_votes_count > 0"),
            "MessagesController.isDialogUnreadForList must include unread reactions and poll votes");

        final String artSrc = new String(Files.readAllBytes(
            new File(androidRoot, "TMessagesProj/src/main/java/org/telegram/ui/iosgram/IosgramWrappedArtLoader.java").toPath()), StandardCharsets.UTF_8);
        check(artSrc.contains("\"artist_v2:\"") && artSrc.contains("scoreDeezerArtistCandidate"),
            "IosgramWrappedArtLoader must bump cache prefix to artist_v2: and score exact artist candidates");

        // 6. Phase 23 invariants: Telegram iOS 13.3 Profile V2 port (APP_VERSION_CODE=7412)
        final String iosgramPkg = "overlay/files/TMessagesProj/src/main/java/org/telegram/ui/iosgram/";
        final String profileActivitySrc = new String(Files.readAllBytes(
            new File(repoRoot, iosgramPkg + "IosgramProfileV2Activity.java").toPath()), StandardCharsets.UTF_8);
        check(profileActivitySrc.contains("EXTRA_FORCE_PROFILE_V1 = \"force_profile_v1\""),
            "IosgramProfileV2Activity must keep the force_profile_v1 escape hatch");
        check(profileActivitySrc.contains("AVATAR_DIAMETER_DP = 120") && profileActivitySrc.contains("AVATAR_RADIUS_DP = 60"),
            "Profile V2 must use the iOS 13.3 120dp avatar (60dp radius)");
        check(profileActivitySrc.contains("new IosgramProfileV2PhotoView") && profileActivitySrc.contains("setMorphState("),
            "Profile V2 must host IosgramProfileV2PhotoView and drive its morph geometry");
        check(profileActivitySrc.contains("new IosgramProfileV2MusicEngine") && profileActivitySrc.contains("setMusicClubState("),
            "Profile V2 must drive the audio-reactive music engine and club light");
        check(profileActivitySrc.contains("openProfileMusicPlaylist()") && profileActivitySrc.contains("playTrackAt("),
            "Long-press on the music island must open the Saved Music playlist sheet without autoplay");
        check(profileActivitySrc.contains("showStarRatingSheet()") && profileActivitySrc.contains("LimitPreviewView"),
            "Profile V2 must expose the tappable star-rating pill sheet");
        check(profileActivitySrc.contains("beginHorizontalSpinDrag(") && profileActivitySrc.contains("snapHeader()"),
            "Profile V2 must wire horizontal ring-spin and ProfileScrollSnap");
        check(profileActivitySrc.contains("GALLERY_OPEN_PULL_DP") && profileActivitySrc.contains("openSingleAvatarPhoto()"),
            "Profile V2 must implement ProfilePull rubber-band with the 32dp gallery stretch");

        final String photoViewSrc = new String(Files.readAllBytes(
            new File(repoRoot, iosgramPkg + "IosgramProfileV2PhotoView.java").toPath()), StandardCharsets.UTF_8);
        check(photoViewSrc.contains("REFLECTION_HEIGHT_DP = 120.0f") && photoViewSrc.contains("ProfileGalleryView"),
            "IosgramProfileV2PhotoView must port the 120dp reflection tail over ProfileGalleryView");
        check(photoViewSrc.contains("unitEllipticalMask") && photoViewSrc.contains("LruCache"),
            "IosgramProfileV2PhotoView must include the elliptical tail fade and cached color sampling");

        final String effectsSrc = new String(Files.readAllBytes(
            new File(repoRoot, iosgramPkg + "IosgramProfileV2Effects.java").toPath()), StandardCharsets.UTF_8);
        check(effectsSrc.contains("suctionMetrics(") && effectsSrc.contains("drawSuctionNeck(") && effectsSrc.contains("stepAndDrawPass("),
            "IosgramProfileV2Effects must expose suction metrics, the C1 neck and the 3D gift orbit passes");
        check(effectsSrc.contains("resolvePeerPalette(") && effectsSrc.contains("buildPhotoSampledPalette("),
            "IosgramProfileV2Effects must resolve peer palettes and photo-sampled palettes");

        final String viewsSrc = new String(Files.readAllBytes(
            new File(repoRoot, iosgramPkg + "IosgramProfileV2Views.java").toPath()), StandardCharsets.UTF_8);
        check(viewsSrc.contains("setHighlightedAction(") && viewsSrc.contains("drawLiquidGlassShape("),
            "IosgramProfileV2Views must keep sibling dimming and the Liquid Glass renderer");
        check(viewsSrc.contains("CARD_CORNER_RADIUS_DP") && viewsSrc.contains("VerificationFooterView"),
            "IosgramProfileV2Views must use 26dp cards and include the verification footer");

        final String musicSrc = new String(Files.readAllBytes(
            new File(repoRoot, iosgramPkg + "IosgramProfileV2MusicEngine.java").toPath()), StandardCharsets.UTF_8);
        check(musicSrc.contains("getBarHeightDp(") && musicSrc.contains("formatTrackLabel(") && musicSrc.contains("seekToFraction("),
            "IosgramProfileV2MusicEngine must expose equalizer bars, track labels and scrubbing");

        final String shaderSrc = new String(Files.readAllBytes(
            new File(repoRoot, "overlay/files/TMessagesProj/src/main/res/raw/ios_profile_gift_drop.agsl").toPath()), StandardCharsets.UTF_8);
        check(shaderSrc.contains("uniform") && shaderSrc.contains("half4 main"),
            "ios_profile_gift_drop.agsl must be an AGSL fragment shader with a half4 main");

        final String filesManifest = new String(Files.readAllBytes(
            new File(repoRoot, "overlay/FILES.txt").toPath()), StandardCharsets.UTF_8);
        check(filesManifest.contains("IosgramProfileV2MusicEngine.java")
            && filesManifest.contains("IosgramProfileV2PhotoView.java")
            && filesManifest.contains("ios_profile_gift_drop.agsl"),
            "overlay/FILES.txt must register the new Profile V2 engine, photo view and AGSL shader");

        final File patch29 = new File(repoRoot, "overlay/patches/0029-phase23-profile-v2-ios133-7412.patch");
        check(patch29.isFile(), "overlay/patches/0029-phase23-profile-v2-ios133-7412.patch must exist");
        final String patch29Src = new String(Files.readAllBytes(patch29.toPath()), StandardCharsets.UTF_8);
        check(patch29Src.contains("IosgramProfileV2Activity") && patch29Src.contains("APP_VERSION_CODE=7412"),
            "0029 patch must wire IosgramProfileV2Activity into SharedMediaLayout and bump the version code");
    }

    private static void testPhase22ArtistExactMatchingAndLabels() {
        check(IosgramWrappedMusic.scoreDeezerArtistCandidate("Korn", "Korn", 3_600_000) > 1_500_000,
            "Exact high-fan 'Korn' must score > 1,500,000");
        check(IosgramWrappedMusic.scoreDeezerArtistCandidate("Korn", "Korn & Pond", 300) == -1,
            "Non-exact 'Korn & Pond' must be rejected (-1)");
        check(!IosgramWrappedMusic.isExactArtistMatch("Korn", "Pond Naravit & Kornchid"),
            "iTunes fallback must reject unrelated Thai pop artist 'Pond Naravit & Kornchid' for 'Korn'");
        check(IosgramWrappedMusic.isExactArtistMatch("Korn", "Korn"),
            "iTunes fallback must accept exact 'Korn'");
        check(IosgramWrappedMusic.isExactArtistMatch("Prodigy", "The Prodigy"),
            "Exact match must allow 'The ' article equivalence");
        check(!IosgramWrappedMusic.hasCyrillicChars("Korn") && IosgramWrappedMusic.hasCyrillicChars("Кишлак"),
            "Cyrillic detection must distinguish Latin vs Russian artist names");
        check("Альт-метал и ню-метал".equals(IosgramWrappedMusic.inferGenreForArtist("flymore", "", null, true)),
            "Flymore must resolve offline to Альт-метал и ню-метал");
        check("Альт-метал и ню-метал".equals(IosgramWrappedMusic.inferGenreForArtist("психея", "", null, true)),
            "Психея must resolve offline to Альт-метал и ню-метал");
        final IosgramWrappedMusic.MentionedArtist ma = new IosgramWrappedMusic.MentionedArtist("Deftones", 5, "Альт-метал и ню-метал");
        check("5 упом.".equals(ma.shortCountLabel(true)) && "5 ment.".equals(ma.shortCountLabel(false)),
            "Short mention label must never exceed compact avatar column width");
    }

    private static void testPhase21WordsTrickyQuizAndFunFacts() {
        // 1. Stop-words / conversational fillers rejected; genuine personal words ("котя", "кайф") preserved
        for (String filler : new String[]{"нет", "хорошо", "почему", "ладно", "понятно", "сегодня", "завтра", "хочу", "думаю"}) {
            check(IosgramWrappedEngine.isFillerWord(filler), "Filler word must be filtered out: " + filler);
        }
        for (String personal : new String[]{"котя", "кайф", "солнышко", "концерт", "сериал", "кофе"}) {
            check(!IosgramWrappedEngine.isFillerWord(personal), "Personal word must be preserved: " + personal);
        }

        // 2. Legacy SQLite snapshot with fillers at top -> Quiz must surface "котя" and never ask #1 person giveaway
        final IosgramWrappedEngine.SnapshotInput in = new IosgramWrappedEngine.SnapshotInput();
        in.year = 2026;
        in.ru = true;
        in.sentMessages = 9200;
        in.wordsWritten = 168_000; // Exact 0,30 of War and Peace (560,000)!
        in.charsWritten = 960_000;
        in.questionsCount = 740;
        in.exclamationsCount = 520;
        in.laughsCount = 610;
        in.nightMessages = 2900;
        in.voiceCount = 90;
        in.roundCount = 35;
        in.voiceSeconds = 4200;
        in.stickersCount = 410;
        in.photosCount = 620;
        in.activeDays = 312;
        in.longestStreak = 78;
        in.busiestDayCount = 215;
        in.peakHour = 1;
        in.peakMonth = 10;
        in.peakWeekday = 5;
        in.byHour[1] = 1150;
        in.byMonth[10] = 1240;
        in.byMonth[11] = 1190;
        in.byMonth[9] = 1080;
        in.byWeekday[5] = 1650;
        in.longestMsgChars = 1920;
        in.longestMsgChat = "Алина";
        in.firstMsgChat = "Алина";

        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Алина", 3100));
        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Максим", 1450));
        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Даша", 680));
        in.topPeople.add(new IosgramWrappedEngine.NamedCount("Илья", 410));

        in.topGroups.add(new IosgramWrappedEngine.NamedCount("Главный чат", 950));
        in.topGroups.add(new IosgramWrappedEngine.NamedCount("Ночной сквад", 610));
        in.topGroups.add(new IosgramWrappedEngine.NamedCount("Универ", 320));

        // Simulate legacy DB rows where "хорошо", "почему", "нет" had higher raw counts than "котя"
        in.topWords.add(new IosgramWrappedEngine.NamedCount("хорошо", 640));
        in.topWords.add(new IosgramWrappedEngine.NamedCount("почему", 510));
        in.topWords.add(new IosgramWrappedEngine.NamedCount("нет", 490));
        in.topWords.add(new IosgramWrappedEngine.NamedCount("котя", 285));
        in.topWords.add(new IosgramWrappedEngine.NamedCount("концерт", 190));
        in.topWords.add(new IosgramWrappedEngine.NamedCount("кофе", 165));
        in.topWords.add(new IosgramWrappedEngine.NamedCount("сериал", 140));

        final List<IosgramWrappedEngine.QuizItem> qs = IosgramWrappedEngine.generateQuizQuestions(in, 77L);
        check(qs.size() >= 10, "Must generate >= 10 tricky questions, got " + qs.size());

        boolean sawWordQ = false;
        for (IosgramWrappedEngine.QuizItem q : qs) {
            check(q.factKey != IosgramWrappedEngine.FactKey.TOP_PERSON_1
                && q.factKey != IosgramWrappedEngine.FactKey.TOP_GROUP_1,
                "Quiz must never ask obvious #1 top chat/group giveaway: " + q.factKey);
            if (q.factKey == IosgramWrappedEngine.FactKey.TOP_WORD_1) {
                sawWordQ = true;
                check("котя".equals(q.canonicalAnswer),
                    "Filtered personal word #1 must be 'котя', got: " + q.canonicalAnswer);
                for (String opt : q.options) {
                    check(!IosgramWrappedEngine.isFillerWord(opt),
                        "Quiz word options must never include stop/filler words, found: " + opt);
                }
            }
        }
        check(sawWordQ, "Quiz must include filtered personal vocabulary question");

        // 3. Visual Fun Facts verification ("0,30 «Войны и мира»" + visual cards + curiosity deck)
        final IosgramWrappedEngine.FunFactsBundle ff = IosgramWrappedEngine.buildFunFacts(in);
        check(ff.visualCards.size() >= 5, "Expected 5 visual comparison cards, got " + ff.visualCards.size());
        check("0,30 «Войны и мира»".equals(ff.visualCards.get(0).heroValue),
            "168,000 words must render as '0,30 «Войны и мира»', got: " + ff.visualCards.get(0).heroValue);
        check(ff.extraDeck.size() >= 5, "Expected >= 5 extra curiosities in deck, got " + ff.extraDeck.size());
    }

    public static void main(String[] args) throws Exception {
        final File repoRoot = new File(args.length > 0 ? args[0] : ".");
        final File androidRoot = new File(args.length > 1 ? args[1] : "/home/user/.cache/repos/android");

        testArtistMentionAndGenreExtraction();
        testSplitMusicCategoriesAndMentionsOnlyRecap();
        testSpecificPersonalPredictions();
        testPhase21WordsTrickyQuizAndFunFacts();
        testPhase22ArtistExactMatchingAndLabels();
        testSourceInvariants(repoRoot, androidRoot);

        System.out.println("=== ALL PHASE 19–23 JVM VERIFICATION TESTS PASSED ===");
    }
}
