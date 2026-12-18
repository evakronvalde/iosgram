package org.telegram.ui.iosgram.assistant;

import android.text.TextUtils;
import android.util.Xml;

import org.json.JSONObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.iosgram.IosgramConfig;
import org.telegram.ui.iosgram.IosgramLangCustomizer;
import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Full-dictionary language editor and generator for the local iOSgram assistant.
 * Operates across all UI strings (~10,000+ Telegram Android XML + compiled {@code R.string}
 * + plural forms + iOS {@code @*} overrides + {@code tab:*} + {@code i18n:*} / {@code txt:*}).
 */
public final class IosgramAssistantLangGen {

    private static final Pattern PROTECT = Pattern.compile(
        "(<[^>]*>|%%|%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z@]|https?://\\S+|t\\.me/\\S+|\\bun\\d\\b|\\*\\*|\\{[^}]*\\}|\\\\n|\\\\t)"
    );

    private static final Pattern JSON_FENCE = Pattern.compile("```(?:json)?\\s*(\\{.*?\\})\\s*```", Pattern.DOTALL);

    private IosgramAssistantLangGen() {
    }

    public static final class ApplyReport {
        public int applied;
        public int skippedBadFmt;
        public int skippedProtected;
        public int totalCustom;
        public int totalDict;
        public final ArrayList<String> sampleKeys = new ArrayList<>();
    }

    public static final class SetResult {
        public final boolean ok;
        public final String message;
        public final ArrayList<String> changedKeys = new ArrayList<>();
        public final ArrayList<String[]> ambiguous = new ArrayList<>();

        SetResult(boolean ok, String message) {
            this.ok = ok;
            this.message = message;
        }
    }

    public static final class StringSlice {
        public final LinkedHashMap<String, String> items = new LinkedHashMap<>();
        public final int offset;
        public final int nextOffset;
        public final int totalScope;
        public final String scope;

        StringSlice(int offset, int nextOffset, int totalScope, String scope) {
            this.offset = offset;
            this.nextOffset = nextOffset;
            this.totalScope = totalScope;
            this.scope = scope;
        }
    }

    public static boolean isLangFileName(String name) {
        if (TextUtils.isEmpty(name)) return false;
        final String low = name.toLowerCase(Locale.US);
        return low.endsWith(".xml") || low.endsWith(".json");
    }

    public static String activeLangName() {
        try {
            final LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
            if (li != null) {
                final String n = !TextUtils.isEmpty(li.name) ? li.name : li.shortName;
                if (!TextUtils.isEmpty(n)) return n + " (" + li.shortName + ")";
            }
        } catch (Throwable ignore) {}
        return IosgramConfig.isRussian() ? "Русский (ru)" : "English (en)";
    }

    public static List<String[]> find(String query, int limit) {
        return IosgramLangCustomizer.searchAllStrings(query, limit);
    }

    /**
     * Edits either an exact localization key (e.g. {@code Online}, {@code @Common.Edit}, {@code tab:chats},
     * {@code i18n:Settings}, {@code Users_one}) or every string whose current/base visible text equals
     * {@code keyOrText}.
     */
    public static SetResult setSingle(String rawTarget, String rawValue) {
        final String target = rawTarget == null ? "" : stripQuotes(rawTarget.trim());
        final String val = rawValue == null ? "" : stripQuotes(rawValue.trim());
        if (target.isEmpty()) {
            return new SetResult(false, IosgramConfig.t("Укажи ключ или текст строки.", "Specify a string key or text."));
        }
        if (val.isEmpty()) {
            return resetSingle(target);
        }

        final LinkedHashMap<String, String> dict = IosgramLangCustomizer.loadFullDictionary();
        final Map<String, String> custom = IosgramLangCustomizer.getAllCustom();

        // 1. Curated entry exact key or alias
        for (IosgramLangCustomizer.Category c : IosgramLangCustomizer.CATEGORIES) {
            for (IosgramLangCustomizer.StringEntry se : c.entries) {
                if (se.key.equals(target) || arrayContains(se.aliases, target)) {
                    final String base = dict.containsKey(se.key) ? dict.get(se.key) : IosgramLangCustomizer.resolveBaseDefault(se.key);
                    if (!IosgramLangCustomizer.validatePlaceholders(base, val)) {
                        return new SetResult(false, badFmtMessage(se.key, base));
                    }
                    IosgramLangCustomizer.saveUndoSnapshot();
                    IosgramLangCustomizer.setEntry(se, val);
                    final SetResult r = new SetResult(true, IosgramConfig.t(
                        "Изменено `" + se.key + "` (+" + se.aliases.length + " алиас.):\n`" + shortVal(base) + "` -> `" + shortVal(val) + "`",
                        "Updated `" + se.key + "` (+" + se.aliases.length + " aliases):\n`" + shortVal(base) + "` -> `" + shortVal(val) + "`"
                    ));
                    r.changedKeys.add(se.key);
                    for (String a : se.aliases) r.changedKeys.add(a);
                    return r;
                }
            }
        }

        // 2. Exact key in full dictionary (or explicit prefixed key)
        if (dict.containsKey(target) || target.startsWith("@") || target.startsWith("tab:")
            || target.startsWith("i18n:") || target.startsWith("txt:")) {
            final String base = dict.get(target);
            if (base != null && !IosgramLangCustomizer.validatePlaceholders(base, val)) {
                return new SetResult(false, badFmtMessage(target, base));
            }
            IosgramLangCustomizer.saveUndoSnapshot();
            IosgramLangCustomizer.setRawKey(target, val);
            final SetResult r = new SetResult(true, IosgramConfig.t(
                "Изменено `" + target + "`:\n`" + shortVal(base != null ? base : target) + "` -> `" + shortVal(val) + "`",
                "Updated `" + target + "`:\n`" + shortVal(base != null ? base : target) + "` -> `" + shortVal(val) + "`"
            ));
            r.changedKeys.add(target);
            return r;
        }

        // 3. Exact match by visible text (case-insensitive)
        final String tl = target.toLowerCase(Locale.ROOT);
        final LinkedHashMap<String, String> exactTextKeys = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : dict.entrySet()) {
            final String k = e.getKey();
            final String bv = e.getValue() == null ? "" : e.getValue();
            final String cv = custom.get(k);
            if (bv.trim().toLowerCase(Locale.ROOT).equals(tl) || (cv != null && cv.trim().toLowerCase(Locale.ROOT).equals(tl))) {
                if (IosgramLangCustomizer.validatePlaceholders(bv, val)) {
                    exactTextKeys.put(k, val);
                }
            }
        }
        if (!exactTextKeys.isEmpty()) {
            // Also include synced aliases from curated categories
            final LinkedHashMap<String, String> toApply = new LinkedHashMap<>(exactTextKeys);
            for (IosgramLangCustomizer.Category c : IosgramLangCustomizer.CATEGORIES) {
                for (IosgramLangCustomizer.StringEntry se : c.entries) {
                    if (exactTextKeys.containsKey(se.key)) {
                        for (String a : se.aliases) toApply.put(a, val);
                    }
                }
            }
            IosgramLangCustomizer.saveUndoSnapshot();
            IosgramLangCustomizer.setBatch(toApply);
            final StringBuilder sb = new StringBuilder();
            sb.append(IosgramConfig.t(
                "Обновлено строк по тексту **«" + target + "»**: **" + toApply.size() + "** -> `" + shortVal(val) + "`\n",
                "Updated strings matching **\"" + target + "\"**: **" + toApply.size() + "** -> `" + shortVal(val) + "`\n"
            ));
            int shown = 0;
            for (String k : toApply.keySet()) {
                if (shown++ < 8) sb.append("- `").append(k).append("`\n");
            }
            if (toApply.size() > 8) sb.append("- ... +").append(toApply.size() - 8);
            final SetResult r = new SetResult(true, sb.toString().trim());
            r.changedKeys.addAll(toApply.keySet());
            return r;
        }

        // 4. Case-insensitive key lookup
        for (String k : dict.keySet()) {
            if (k.equalsIgnoreCase(target)) {
                final String base = dict.get(k);
                if (base != null && !IosgramLangCustomizer.validatePlaceholders(base, val)) {
                    return new SetResult(false, badFmtMessage(k, base));
                }
                IosgramLangCustomizer.saveUndoSnapshot();
                IosgramLangCustomizer.setRawKey(k, val);
                final SetResult r = new SetResult(true, IosgramConfig.t(
                    "Изменено `" + k + "`:\n`" + shortVal(base != null ? base : k) + "` -> `" + shortVal(val) + "`",
                    "Updated `" + k + "`:\n`" + shortVal(base != null ? base : k) + "` -> `" + shortVal(val) + "`"
                ));
                r.changedKeys.add(k);
                return r;
            }
        }

        // 5. Fallback: offer top partial matches (or direct txt: override for IosgramConfig.t)
        final List<String[]> hits = IosgramLangCustomizer.searchAllStrings(target, 6);
        final SetResult r = new SetResult(false, hits.isEmpty()
            ? IosgramConfig.t(
                "Строка **«" + target + "»** не найдена в словаре (" + dict.size() + " строк). Можно задать прямо как `txt:" + target + " = " + val + "` (для надписей iOSgram) или использовать `/lang find`.",
                "String **\"" + target + "\"** was not found in the dictionary (" + dict.size() + " strings). You can set `txt:" + target + " = " + val + "` or run `/lang find`."
            )
            : IosgramConfig.t(
                "Точного совпадения для **«" + target + "»** нет. Похожие ключи ниже — нажми нужный или укажи ключ:",
                "No exact match for **\"" + target + "\"**. Closest keys below:"
            ));
        r.ambiguous.addAll(hits);
        return r;
    }

    public static SetResult resetSingle(String rawKey) {
        final String key = rawKey == null ? "" : stripQuotes(rawKey.trim());
        if (key.isEmpty()) {
            return new SetResult(false, IosgramConfig.t("Укажи ключ строки для сброса.", "Specify a key to reset."));
        }
        IosgramLangCustomizer.saveUndoSnapshot();
        for (IosgramLangCustomizer.Category c : IosgramLangCustomizer.CATEGORIES) {
            for (IosgramLangCustomizer.StringEntry se : c.entries) {
                if (se.key.equals(key)) {
                    IosgramLangCustomizer.setEntry(se, "");
                    return new SetResult(true, IosgramConfig.t("Строка `" + key + "` сброшена.", "Reset `" + key + "`."));
                }
            }
        }
        IosgramLangCustomizer.setRawKey(key, "");
        return new SetResult(true, IosgramConfig.t("Строка `" + key + "` сброшена.", "Reset `" + key + "`."));
    }

    /** Replaces {@code find} with {@code replace} across all unprotected strings, keeping placeholders intact. */
    public static ApplyReport replaceAll(String find, String replace, boolean ignoreCase) {
        final ApplyReport rep = new ApplyReport();
        if (TextUtils.isEmpty(find)) return rep;
        final LinkedHashMap<String, String> dict = IosgramLangCustomizer.loadFullDictionary();
        final Map<String, String> custom = IosgramLangCustomizer.getAllCustom();
        rep.totalDict = dict.size();
        final int flags = ignoreCase ? (Pattern.LITERAL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE) : Pattern.LITERAL;
        final Pattern pat = Pattern.compile(find, flags);
        final String repl = replace == null ? "" : replace;

        final LinkedHashMap<String, String> batch = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : dict.entrySet()) {
            final String k = e.getKey();
            if (IosgramLangCustomizer.isProtectedKey(k)) {
                rep.skippedProtected++;
                continue;
            }
            final String base = e.getValue() == null ? "" : e.getValue();
            final String cur = custom.containsKey(k) ? custom.get(k) : base;
            if (TextUtils.isEmpty(cur)) continue;
            final String next = transformUnprotected(cur, seg -> replacePreservingCase(seg, pat, repl, ignoreCase));
            if (!next.equals(cur) && !next.trim().isEmpty()) {
                if (IosgramLangCustomizer.validatePlaceholders(base, next)) {
                    batch.put(k, next);
                    if (rep.sampleKeys.size() < 8) rep.sampleKeys.add(k);
                } else {
                    rep.skippedBadFmt++;
                }
            }
        }
        if (!batch.isEmpty()) {
            IosgramLangCustomizer.saveUndoSnapshot();
            IosgramLangCustomizer.setBatch(batch);
            rep.applied = batch.size();
        }
        rep.totalCustom = IosgramLangCustomizer.customCount();
        return rep;
    }

    /** Applies an instant zero-token style transform across all strings in the dictionary. */
    public static ApplyReport applyStylePreset(String preset) {
        final ApplyReport rep = new ApplyReport();
        final LinkedHashMap<String, String> dict = IosgramLangCustomizer.loadFullDictionary();
        final Map<String, String> custom = IosgramLangCustomizer.getAllCustom();
        rep.totalDict = dict.size();
        final Locale loc = IosgramConfig.isRussian() ? new Locale("ru") : Locale.ROOT;
        final LinkedHashMap<String, String> batch = new LinkedHashMap<>();

        for (Map.Entry<String, String> e : dict.entrySet()) {
            final String k = e.getKey();
            if (IosgramLangCustomizer.isProtectedKey(k)) {
                rep.skippedProtected++;
                continue;
            }
            final String base = e.getValue() == null ? "" : e.getValue();
            final String cur = custom.containsKey(k) ? custom.get(k) : base;
            if (TextUtils.isEmpty(cur)) continue;
            final String next;
            switch (preset) {
                case "lower_all":
                    next = transformUnprotected(cur, seg -> lowerWordsKeepAcronyms(seg, loc));
                    break;
                case "lower_first":
                    next = lowerFirstLetter(cur, loc);
                    break;
                case "upper":
                    next = transformUnprotected(cur, seg -> seg.toUpperCase(loc));
                    break;
                case "title":
                    next = transformUnprotected(cur, seg -> toTitleWords(seg, loc));
                    break;
                case "no_dots":
                    next = (cur.endsWith(".") && !cur.endsWith("...") && cur.length() <= 140)
                        ? cur.substring(0, cur.length() - 1) : cur;
                    break;
                case "e_from_yo":
                    next = transformUnprotected(cur, seg -> seg.replace('ё', 'е').replace('Ё', 'Е'));
                    break;
                default:
                    next = cur;
                    break;
            }
            if (!next.equals(cur) && !next.trim().isEmpty()) {
                if (IosgramLangCustomizer.validatePlaceholders(base, next)) {
                    batch.put(k, next);
                    if (rep.sampleKeys.size() < 8) rep.sampleKeys.add(k);
                } else {
                    rep.skippedBadFmt++;
                }
            }
        }
        if (!batch.isEmpty()) {
            IosgramLangCustomizer.saveUndoSnapshot();
            IosgramLangCustomizer.setBatch(batch);
            rep.applied = batch.size();
        }
        rep.totalCustom = IosgramLangCustomizer.customCount();
        return rep;
    }

    /** Applies a validated map of {@code key -> newValue} edits (e.g. from AI or imported file). */
    public static ApplyReport applyMap(Map<String, String> edits, boolean saveUndo, boolean allowProtected) {
        final ApplyReport rep = new ApplyReport();
        if (edits == null || edits.isEmpty()) return rep;
        final LinkedHashMap<String, String> dict = IosgramLangCustomizer.loadFullDictionary();
        rep.totalDict = dict.size();
        final LinkedHashMap<String, String> valid = new LinkedHashMap<>();

        for (Map.Entry<String, String> e : edits.entrySet()) {
            final String k = e.getKey() == null ? "" : e.getKey().trim();
            final String v = e.getValue() == null ? "" : e.getValue().trim();
            if (k.isEmpty() || k.startsWith("__") || "format".equals(k) || "baseLang".equals(k)) continue;
            if (!allowProtected && IosgramLangCustomizer.isProtectedKey(k)) {
                rep.skippedProtected++;
                continue;
            }
            if (v.isEmpty()) continue;
            final String base = dict.get(k);
            if (base == null) continue;
            if (!IosgramLangCustomizer.validatePlaceholders(base, v)) {
                rep.skippedBadFmt++;
                continue;
            }
            valid.put(k, v);
            if (rep.sampleKeys.size() < 10) rep.sampleKeys.add(k);
        }
        if (!valid.isEmpty()) {
            if (saveUndo) IosgramLangCustomizer.saveUndoSnapshot();
            IosgramLangCustomizer.setBatch(valid);
            rep.applied = valid.size();
        }
        rep.totalCustom = IosgramLangCustomizer.customCount();
        return rep;
    }

    /** Selects a slice of strings for AI rewriting (curated core, category, query, or paginated full dictionary). */
    public static StringSlice pickStringsForAi(String rawScope, int offset, int limit) {
        final String scope = TextUtils.isEmpty(rawScope) ? "core" : rawScope.trim().toLowerCase(Locale.ROOT);
        final int cap = Math.max(10, Math.min(120, limit));
        final int start = Math.max(0, offset);
        final LinkedHashMap<String, String> dict = IosgramLangCustomizer.loadFullDictionary();
        final Map<String, String> custom = IosgramLangCustomizer.getAllCustom();
        final ArrayList<String[]> pool = new ArrayList<>();

        if ("core".equals(scope)) {
            for (IosgramLangCustomizer.Category c : IosgramLangCustomizer.CATEGORIES) {
                for (IosgramLangCustomizer.StringEntry se : c.entries) {
                    if (IosgramLangCustomizer.isProtectedKey(se.key)) continue;
                    final String val = custom.containsKey(se.key) ? custom.get(se.key) : dict.get(se.key);
                    if (!TextUtils.isEmpty(val)) pool.add(new String[]{se.key, val});
                }
            }
        } else {
            IosgramLangCustomizer.Category matchedCat = null;
            for (IosgramLangCustomizer.Category c : IosgramLangCustomizer.CATEGORIES) {
                if (c.id.equalsIgnoreCase(scope)) { matchedCat = c; break; }
            }
            if (matchedCat != null) {
                for (IosgramLangCustomizer.StringEntry se : matchedCat.entries) {
                    final String val = custom.containsKey(se.key) ? custom.get(se.key) : dict.get(se.key);
                    if (!TextUtils.isEmpty(val)) pool.add(new String[]{se.key, val});
                }
            } else if ("all".equals(scope)) {
                for (Map.Entry<String, String> e : dict.entrySet()) {
                    final String k = e.getKey();
                    if (IosgramLangCustomizer.isProtectedKey(k)) continue;
                    final String val = custom.containsKey(k) ? custom.get(k) : e.getValue();
                    if (!TextUtils.isEmpty(val) && val.length() <= 180) {
                        pool.add(new String[]{k, val});
                    }
                }
            } else {
                for (String[] hit : IosgramLangCustomizer.searchAllStrings(scope, 400)) {
                    if (!IosgramLangCustomizer.isProtectedKey(hit[0]) && !TextUtils.isEmpty(hit[1])) {
                        pool.add(new String[]{hit[0], custom.containsKey(hit[0]) ? custom.get(hit[0]) : hit[1]});
                    }
                }
            }
        }

        final int end = Math.min(pool.size(), start + cap);
        final StringSlice slice = new StringSlice(start, end, pool.size(), scope);
        for (int i = start; i < end; i++) {
            slice.items.put(pool.get(i)[0], pool.get(i)[1]);
        }
        return slice;
    }

    /** Exports an Android/Telegram localization XML file ({@code full=true} includes all ~10k+ strings). */
    public static File exportXml(String displayName, String langCode, boolean full) {
        final String safeCode = TextUtils.isEmpty(langCode)
            ? ("iosgram_" + (IosgramConfig.isRussian() ? "ru" : "en"))
            : langCode.replaceAll("[^a-zA-Z0-9_-]", "").toLowerCase(Locale.US);
        final String title = TextUtils.isEmpty(displayName)
            ? IosgramConfig.t("iOSgram Свой язык", "iOSgram Custom")
            : displayName.trim().replace("&", " ").replace("|", " ");
        final File out = new File(IosgramAssistantConfig.mediaDir(),
            safeCode + (full ? "_full_" : "_diff_") + (System.currentTimeMillis() % 100000) + ".xml");
        try {
            final LinkedHashMap<String, String> merged = new LinkedHashMap<>();
            if (full) {
                merged.putAll(IosgramLangCustomizer.loadFullDictionary());
            }
            merged.putAll(IosgramLangCustomizer.getAllCustom());
            final String plural = IosgramConfig.isRussian() ? "ru" : "en";
            merged.put("LanguageName", title);
            merged.put("LanguageNameInEnglish", title);
            merged.put("LanguageCode", safeCode);
            merged.put("PluralCode", plural);

            final StringBuilder sb = new StringBuilder(full ? 512 * 1024 : 8192);
            sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n");
            for (Map.Entry<String, String> e : merged.entrySet()) {
                final String k = e.getKey();
                final String v = e.getValue();
                if (TextUtils.isEmpty(k) || v == null) continue;
                // Telegram XML cannot use spaces/quotes in <string name="...">; skip i18n:/txt: keys with special chars
                if (k.startsWith("i18n:") || k.startsWith("txt:")) continue;
                if (!k.matches("[A-Za-z0-9_@.-]+")) continue;
                sb.append("    <string name=\"").append(xmlAttrEscape(k)).append("\">")
                    .append(xmlTextEscape(v)).append("</string>\n");
            }
            sb.append("</resources>\n");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
            return out.isFile() ? out : null;
        } catch (Throwable e) {
            FileLog.e(e);
            if (out.exists()) out.delete();
            return null;
        }
    }

    /** Exports all custom overrides (including {@code @iOS.*}, {@code tab:*}, {@code i18n:*}, {@code txt:*}) to JSON. */
    public static File exportJson() {
        final File out = new File(IosgramAssistantConfig.mediaDir(),
            "iosgram_lang_" + (System.currentTimeMillis() % 100000) + ".json");
        try (FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(IosgramLangCustomizer.exportJson().getBytes(StandardCharsets.UTF_8));
            return out.isFile() ? out : null;
        } catch (Throwable e) {
            FileLog.e(e);
            if (out.exists()) out.delete();
            return null;
        }
    }

    /** Imports a {@code .xml} Telegram langpack or {@code .json} custom-strings file into {@link IosgramLangCustomizer}. */
    public static ApplyReport importFile(File file) {
        final ApplyReport rep = new ApplyReport();
        if (file == null || !file.isFile()) return rep;
        final String low = file.getName().toLowerCase(Locale.US);
        if (low.endsWith(".json")) {
            try (FileInputStream fis = new FileInputStream(file)) {
                final byte[] buf = new byte[(int) Math.min(file.length(), 24L * 1024 * 1024)];
                int off = 0, n;
                while (off < buf.length && (n = fis.read(buf, off, buf.length - off)) > 0) off += n;
                final String raw = new String(buf, 0, off, StandardCharsets.UTF_8);
                IosgramLangCustomizer.saveUndoSnapshot();
                final int cnt = IosgramLangCustomizer.importJson(raw);
                rep.applied = Math.max(0, cnt);
                rep.totalCustom = IosgramLangCustomizer.customCount();
                return rep;
            } catch (Throwable e) {
                FileLog.e(e);
                return rep;
            }
        }
        // XML import
        final LinkedHashMap<String, String> parsed = new LinkedHashMap<>();
        try (FileInputStream fis = new FileInputStream(file);
             InputStreamReader isr = new InputStreamReader(fis, StandardCharsets.UTF_8)) {
            final XmlPullParser xp = Xml.newPullParser();
            xp.setInput(isr);
            int ev = xp.getEventType();
            String curName = null;
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    if ("string".equals(xp.getName())) {
                        curName = xp.getAttributeValue(null, "name");
                    }
                } else if (ev == XmlPullParser.TEXT && curName != null) {
                    final String txt = xp.getText();
                    if (txt != null) {
                        final String prev = parsed.get(curName);
                        parsed.put(curName, (prev == null ? "" : prev) + xmlTextUnescape(txt));
                    }
                } else if (ev == XmlPullParser.END_TAG && "string".equals(xp.getName())) {
                    curName = null;
                }
                ev = xp.next();
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // Only import entries that differ from base dictionary (keeps storage fast when importing full 10k XML)
        final LinkedHashMap<String, String> dict = IosgramLangCustomizer.loadFullDictionary();
        final LinkedHashMap<String, String> diff = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : parsed.entrySet()) {
            final String k = e.getKey();
            final String v = e.getValue();
            if ("LanguageName".equals(k) || "LanguageNameInEnglish".equals(k)
                || "LanguageCode".equals(k) || "PluralCode".equals(k) || "BaseLangCode".equals(k)) continue;
            final String base = dict.get(k);
            if (base == null || !base.equals(v)) {
                diff.put(k, v);
            }
        }
        return applyMap(diff.isEmpty() ? parsed : diff, true, false);
    }

    /** Installs an exported Telegram XML file as a selectable local language in Telegram's Language settings. */
    public static boolean applyAsLocalTelegramPack(File xmlFile, int account) {
        if (xmlFile == null || !xmlFile.isFile()) return false;
        try {
            final boolean ok = LocaleController.getInstance().applyLanguageFile(xmlFile, account);
            if (ok) IosgramLangCustomizer.clearDictionaryCache();
            return ok;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        }
    }

    /** Extracts a JSON {@code key -> string} map from a raw string or fenced ```json``` block. */
    public static LinkedHashMap<String, String> parseJsonMap(String raw) {
        final LinkedHashMap<String, String> out = new LinkedHashMap<>();
        if (TextUtils.isEmpty(raw)) return out;
        String candidate = raw.trim();
        final Matcher fm = JSON_FENCE.matcher(raw);
        if (fm.find()) {
            candidate = fm.group(1);
        } else {
            final int s = candidate.indexOf('{');
            final int e = candidate.lastIndexOf('}');
            if (s >= 0 && e > s) candidate = candidate.substring(s, e + 1);
        }
        try {
            final JSONObject jo = new JSONObject(candidate);
            final JSONObject target = jo.optJSONObject("strings") != null ? jo.getJSONObject("strings") : jo;
            final Iterator<String> it = target.keys();
            while (it.hasNext()) {
                final String k = it.next();
                final Object v = target.opt(k);
                if (k != null && (v instanceof String || v instanceof Boolean)) {
                    out.put(k, String.valueOf(v));
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return out;
    }

    // ---- Text transformation helpers ----

    private interface SegFn {
        String apply(String segment);
    }

    private static String transformUnprotected(String input, SegFn fn) {
        final StringBuilder out = new StringBuilder(input.length());
        final Matcher m = PROTECT.matcher(input);
        int pos = 0;
        while (m.find()) {
            if (m.start() > pos) out.append(fn.apply(input.substring(pos, m.start())));
            out.append(m.group());
            pos = m.end();
        }
        if (pos < input.length()) out.append(fn.apply(input.substring(pos)));
        return out.toString();
    }

    private static String replacePreservingCase(String seg, Pattern pat, String repl, boolean ignoreCase) {
        final Matcher m = pat.matcher(seg);
        if (!m.find()) return seg;
        final StringBuffer sb = new StringBuffer();
        do {
            final String found = m.group();
            String r = repl;
            if (ignoreCase && !found.isEmpty() && !repl.isEmpty() && Character.isUpperCase(found.charAt(0))) {
                if (found.length() >= 2 && isAllUpper(found)) {
                    r = repl.toUpperCase(Locale.ROOT);
                } else {
                    r = Character.toUpperCase(repl.charAt(0)) + repl.substring(1);
                }
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r));
        } while (m.find());
        m.appendTail(sb);
        return sb.toString();
    }

    private static boolean isAllUpper(String s) {
        boolean any = false;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (Character.isLetter(c)) {
                any = true;
                if (!Character.isUpperCase(c)) return false;
            }
        }
        return any;
    }

    private static String lowerWordsKeepAcronyms(String seg, Locale loc) {
        final StringBuilder out = new StringBuilder(seg.length());
        int i = 0, n = seg.length();
        while (i < n) {
            final char c = seg.charAt(i);
            if (!Character.isLetter(c)) { out.append(c); i++; continue; }
            int j = i;
            while (j < n && Character.isLetter(seg.charAt(j))) j++;
            final String w = seg.substring(i, j);
            out.append((w.length() >= 2 && isAllUpper(w)) ? w : w.toLowerCase(loc));
            i = j;
        }
        return out.toString();
    }

    private static String lowerFirstLetter(String input, Locale loc) {
        final StringBuilder out = new StringBuilder(input);
        for (int i = 0; i < out.length(); i++) {
            final char c = out.charAt(i);
            if (c == '<' || c == '%' || c == '\\') break;
            if (Character.isLetter(c)) {
                if (i + 1 < out.length() && Character.isUpperCase(out.charAt(i + 1))) break; // acronym
                out.setCharAt(i, Character.toLowerCase(c));
                break;
            }
        }
        return out.toString();
    }

    private static String toTitleWords(String seg, Locale loc) {
        final StringBuilder out = new StringBuilder(seg.length());
        boolean nextCap = true;
        for (int i = 0; i < seg.length(); i++) {
            final char c = seg.charAt(i);
            if (Character.isLetter(c)) {
                out.append(nextCap ? Character.toUpperCase(c) : c);
                nextCap = false;
            } else {
                out.append(c);
                nextCap = Character.isWhitespace(c) || c == '-' || c == '/';
            }
        }
        return out.toString();
    }

    private static boolean arrayContains(String[] arr, String target) {
        if (arr == null) return false;
        for (String s : arr) if (target.equals(s)) return true;
        return false;
    }

    private static String stripQuotes(String s) {
        if (s.length() >= 2) {
            final char a = s.charAt(0), b = s.charAt(s.length() - 1);
            if ((a == '"' && b == '"') || (a == '\'' && b == '\'') || (a == '`' && b == '`') || (a == '«' && b == '»')) {
                return s.substring(1, s.length() - 1).trim();
            }
        }
        return s;
    }

    private static String shortVal(String s) {
        if (s == null) return "";
        final String one = s.replace("\n", "\\n");
        return one.length() > 70 ? one.substring(0, 67) + "..." : one;
    }

    private static String badFmtMessage(String key, String base) {
        return IosgramConfig.t(
            "В строке `" + key + "` нужно сохранить спец-метки (`%s`, `%d`, `%1$s`, `un1`) из оригинала:\n`" + shortVal(base) + "`",
            "String `" + key + "` must keep all placeholder tokens (`%s`, `%d`, `%1$s`, `un1`) from:\n`" + shortVal(base) + "`"
        );
    }

    private static String xmlAttrEscape(String s) {
        return s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String xmlTextEscape(String s) {
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace("\t", "\\t")
            .replace("'", "\\'")
            .replace("\"", "\\\"");
    }

    private static String xmlTextUnescape(String s) {
        return s.replace("\\n", "\n")
            .replace("\\t", "\t")
            .replace("\\'", "'")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\");
    }
}
