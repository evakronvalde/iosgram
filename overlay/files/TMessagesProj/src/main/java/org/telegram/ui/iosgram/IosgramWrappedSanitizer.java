package org.telegram.ui.iosgram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Positive-selection privacy guard shared by AI payloads and visual queries.
 *
 * <p>Natural language is rejected rather than "almost anonymized". Public catalog labels (for example an artist
 * or a game) use a separate path from free-form utterances. This class has no Android dependencies so canary
 * fixtures run in the ordinary JVM test suite.</p>
 */
public final class IosgramWrappedSanitizer {
    public static final int MAX_DIGEST_BYTES = 24 * 1024;
    public static final int MAX_UTTERANCE_CHARS = 220;

    private static final Pattern FULL_NAME = Pattern.compile("(?u)(?:^|\\s)[\\p{Lu}][\\p{Ll}'’\\-]{2,}\\s+[\\p{Lu}][\\p{Ll}'’\\-]{2,}(?:\\s+[\\p{Lu}][\\p{Ll}'’\\-]{2,})?");
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<!\\d)\\d{5,}(?!\\d)");
    private static final Pattern PRIVATE_PLACE = Pattern.compile("(?iu)(?:\\b(?:ул(?:ица|\\.)|проспект|пр\\.|переулок|пер\\.|шоссе|набережная|дом|корпус|строение|квартира|кв\\.|подъезд|офис|пос[ёе]лок|деревня|снт)\\b[^.!?\\n]{0,60}\\d|\\b\\d{6}\\b|home address|street address|apartment\\s*#?\\d)");
    private static final Pattern THIRD_PARTY = Pattern.compile("(?iu)(?:номер (?:мамы|папы|жены|мужа|брата|сестры|друга|подруги)|его (?:паспорт|адрес|телефон)|е[её] (?:паспорт|адрес|телефон)|не говори никому|только между нами)");
    private static final Pattern QUERY_ALLOWED = Pattern.compile("^[a-z][a-z0-9\\- ]{3,95}$");
    private static final Pattern QUERY_SENSITIVE = Pattern.compile("(?i)(?:password|passport|medical|diagnosis|depress|abortion|pregnan|nude|porn|sexual|religion|orientation|passcode|private key|seed phrase|home address|phone|email)");
    private static final Pattern HEX = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final Set<String> ABSTRACT_ONLY = new HashSet<>(Arrays.asList(
        "aesthetic", "aesthetics", "vibe", "vibes", "energy", "mood", "moody", "cinematic", "style", "energy",
        "digital", "nomad", "sad", "happy", "cozy", "dark", "light", "soft", "dreamy", "vintage", "retro",
        "beautiful", "cool", "nice", "artistic", "editorial", "minimal", "minimalist", "ethereal", "nostalgic"
    ));
    private static final Set<String> QUERY_STOP = new HashSet<>(Arrays.asList(
        "a", "an", "and", "the", "of", "in", "on", "at", "with", "for", "from", "to", "by", "my", "your", "our"
    ));

    private IosgramWrappedSanitizer() {}

    public static String cleanUtterance(String raw) {
        if (raw == null) return null;
        String text = stripControls(raw).replaceAll("\\s+", " ").trim();
        if (text.length() < 12) return null;
        if (text.length() > MAX_UTTERANCE_CHARS) {
            int cut = text.lastIndexOf(' ', MAX_UTTERANCE_CHARS - 1);
            if (cut < 80) return null;
            text = text.substring(0, cut).trim();
        }
        if (IosgramWrappedSharedCode.isSensitive(text) || IosgramWrappedSharedCode.containsPii(text)) return null;
        if (FULL_NAME.matcher(text).find() || LONG_NUMBER.matcher(text).find()
            || PRIVATE_PLACE.matcher(text).find() || THIRD_PARTY.matcher(text).find()) return null;
        // Reject standalone identifiers/order codes that are too short for HIGH_ENTROPY but still searchable.
        if (text.matches("(?i).*(?:заказ|order|ticket|билет|бронь|booking)\\s*[#№:]?\\s*[a-z0-9\\-]{6,}.*")) return null;
        int letters = 0;
        for (int i = 0; i < text.length(); i++) if (Character.isLetter(text.charAt(i))) letters++;
        if (letters < 8) return null;
        return text;
    }

    /** Public catalog entities only. Never use this as permission to send an arbitrary private noun phrase. */
    public static String cleanPublicLabel(String raw, int maxChars) {
        if (raw == null) return null;
        String s = stripControls(raw).replaceAll("\\s+", " ").trim();
        if (s.isEmpty() || s.length() > maxChars || IosgramWrappedSharedCode.isSensitive(s)
            || IosgramWrappedSharedCode.containsPii(s) || PRIVATE_PLACE.matcher(s).find()) return null;
        return s;
    }

    /** Creative copy may be playful, but cannot introduce PII, sensitive traits or new numeric user claims. */
    public static String cleanCreativeText(String raw, int maxChars, boolean allowArtisticYear) {
        if (raw == null) return null;
        String s = stripControls(raw).replaceAll("\\s+", " ").trim();
        if (s.length() < 2 || s.length() > maxChars || IosgramWrappedSharedCode.isSensitive(s)
            || IosgramWrappedSharedCode.containsPii(s) || FULL_NAME.matcher(s).find()
            || PRIVATE_PLACE.matcher(s).find() || THIRD_PARTY.matcher(s).find()) return null;
        if (!allowArtisticYear) {
            for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) return null;
        } else if (s.indexOf('%') >= 0 || LONG_NUMBER.matcher(s).find() || s.matches(".*(?<!\\d)\\d{1,3}(?!\\d).*")) return null;
        return s;
    }

    /** Strict Openverse query contract: visible English scene, 2–4 words, no abstract-only "energy" query. */
    public static String cleanEnglishQuery(String raw) {
        if (raw == null) return null;
        String q = stripControls(raw).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\- ]", " ")
            .replaceAll("\\s+", " ").trim();
        if (!QUERY_ALLOWED.matcher(q).matches() || QUERY_SENSITIVE.matcher(q).find()) return null;
        String[] words = q.split(" ");
        if (words.length < 2 || words.length > 4) return null;
        boolean concrete = false;
        Set<String> unique = new HashSet<>();
        for (String w : words) {
            if (w.length() < 2 || w.length() > 24 || !unique.add(w) || w.matches("\\d+")) return null;
            if (!ABSTRACT_ONLY.contains(w) && !QUERY_STOP.contains(w)) concrete = true;
        }
        return concrete ? q : null;
    }

    public static List<String> cleanQueries(Iterable<String> raw, int limit) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (raw != null) {
            for (String q : raw) {
                String clean = cleanEnglishQuery(q);
                if (clean != null && seen.add(clean)) {
                    out.add(clean);
                    if (out.size() >= limit) break;
                }
            }
        }
        return out;
    }

    public static int parseColor(String raw, int fallback) {
        if (raw == null || !HEX.matcher(raw.trim()).matches()) return fallback;
        try {
            return 0xFF000000 | Integer.parseInt(raw.trim().substring(1), 16);
        } catch (Throwable ignore) {
            return fallback;
        }
    }

    public static String colorHex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    public static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest((value != null ? value : "").getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(64);
            for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
            return out.toString();
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    public static int utf8Size(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }

    /** Final defense-in-depth scan of a serialized request. URLs are not expected anywhere in an AiDigest. */
    public static boolean isSerializedDigestSafe(String json) {
        if (json == null || utf8Size(json) > MAX_DIGEST_BYTES) return false;
        if (IosgramWrappedSharedCode.isSensitive(json)) return false;
        if (IosgramWrappedSharedCode.containsPii(json)) return false;
        if (FULL_NAME.matcher(json).find() || PRIVATE_PLACE.matcher(json).find() || THIRD_PARTY.matcher(json).find()) return false;
        String lower = json.toLowerCase(Locale.ROOT);
        String[] forbiddenKeys = {"\"dialog_id\"", "\"peer_id\"", "\"user_id\"", "\"message_id\"", "\"username\"",
            "\"timestamp\"", "\"phone\"", "\"email\"", "\"raw_url\"", "\"avatar\""};
        for (String key : forbiddenKeys) if (lower.contains(key)) return false;
        return true;
    }

    private static String stripControls(String raw) {
        StringBuilder b = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length();) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            int type = Character.getType(cp);
            if (type == Character.FORMAT || type == Character.CONTROL || type == Character.SURROGATE
                || type == Character.UNASSIGNED || cp == 0xFEFF) {
                if (cp == '\n' || cp == '\t') b.append(' ');
            } else {
                b.appendCodePoint(cp);
            }
        }
        return b.toString();
    }
}
