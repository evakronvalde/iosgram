package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Pure deterministic Openverse attribution formatter shared by captions, PNG sidecars and Reel sidecars. */
public final class IosgramWrappedCredits {
    private IosgramWrappedCredits() {}

    public static final class Entry {
        public final String id, title, creator, creatorUrl, licenseLabel, licenseUrl, landingUrl, changes;

        public Entry(String id, String title, String creator, String creatorUrl, String licenseLabel,
                     String licenseUrl, String landingUrl, String changes) {
            this.id = clean(id); this.title = clean(title); this.creator = clean(creator); this.creatorUrl = clean(creatorUrl);
            this.licenseLabel = clean(licenseLabel); this.licenseUrl = clean(licenseUrl);
            this.landingUrl = clean(landingUrl); this.changes = clean(changes);
        }

        public String key() {
            return !id.isEmpty() ? id : title + "\u0000" + creator + "\u0000" + landingUrl + "\u0000" + licenseUrl;
        }

        public String full(boolean ru) {
            StringBuilder b = new StringBuilder();
            if (!title.isEmpty()) b.append('«').append(title).append("» ");
            if (!creator.isEmpty()) {
                b.append(ru ? "— " : "by ").append(creator);
                if (!creatorUrl.isEmpty()) b.append(" (").append(creatorUrl).append(')');
                b.append(". ");
            }
            b.append(licenseLabel.isEmpty() ? "Openverse" : licenseLabel);
            if (!licenseUrl.isEmpty()) b.append(" · ").append(licenseUrl);
            if (!landingUrl.isEmpty()) b.append('\n').append(landingUrl);
            if (!changes.isEmpty()) b.append(ru ? "\nИзменения: " : "\nChanges: ").append(changes);
            return b.toString().trim();
        }
    }

    public static List<Entry> deduplicate(List<Entry> input) {
        Set<String> seen = new LinkedHashSet<>();
        List<Entry> result = new ArrayList<>();
        if (input != null) for (Entry entry : input) if (entry != null && seen.add(entry.key())) result.add(entry);
        return result;
    }

    /** Complete entries only: never slices a creator, source or license URL to satisfy a caption budget. */
    public static String format(List<Entry> input, boolean ru, int maxChars) {
        List<Entry> entries = deduplicate(input);
        if (entries.isEmpty()) return ru
            ? "iOSgram Crystalline Atlas — процедурная графика и/или личные кадры пользователя."
            : "iOSgram Crystalline Atlas — procedural artwork and/or user-owned photos.";
        String header = ru ? "Кадры и открытые лицензии (Openverse):" : "Visuals and open licenses (Openverse):";
        StringBuilder out = new StringBuilder(header);
        for (Entry entry : entries) {
            String block = "\n\n• " + entry.full(ru);
            if (maxChars > 0 && out.length() + block.length() > maxChars) break;
            out.append(block);
        }
        return out.toString();
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }
}
