package org.telegram.ui.iosgram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;

/**
 * Explicit account-wide timezone policy. A valid IANA zone locked at first v7 sync is reused for
 * year bounds, local_day/hour, streak reference and Shared Code adoption days after device travel.
 * Legacy rows without a zone ID are inferred from persisted UTC timestamp + offset evidence and
 * remain explicitly marked as assumed until an authoritative rebuild.
 */
public final class IosgramWrappedTimePolicy {
    private static final Pattern FIXED = Pattern.compile("^GMT([+-])(\\d{2}):(\\d{2})$");
    private static final Set<String> AVAILABLE = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList(TimeZone.getAvailableIDs())));

    private IosgramWrappedTimePolicy() {}

    public static final class Sample {
        public final long tsUtc;
        public final int offsetMinutes;
        public Sample(long tsUtc, int offsetMinutes) {
            this.tsUtc = tsUtc; this.offsetMinutes = offsetMinutes;
        }
    }

    public static final class Inference {
        public final String zoneId;
        public final boolean assumed;
        public final boolean mismatch;
        Inference(String zoneId, boolean assumed, boolean mismatch) {
            this.zoneId = zoneId; this.assumed = assumed; this.mismatch = mismatch;
        }
    }

    public static boolean isValidZoneId(String id) {
        if (id == null || id.isEmpty() || id.length() > 64) return false;
        if (AVAILABLE.contains(id) || "UTC".equals(id) || "GMT".equals(id)) return true;
        java.util.regex.Matcher m = FIXED.matcher(id);
        if (!m.matches()) return false;
        try {
            int hour = Integer.parseInt(m.group(2)), minute = Integer.parseInt(m.group(3));
            return minute >= 0 && minute < 60 && hour >= 0 && (hour < 18 || (hour == 18 && minute == 0));
        } catch (Throwable ignore) { return false; }
    }

    public static String deviceZoneId() {
        final String id = TimeZone.getDefault().getID();
        return isValidZoneId(id) ? id : "UTC";
    }

    public static String lockedOrDevice(String storedZoneId, String currentDeviceZoneId) {
        if (isValidZoneId(storedZoneId)) return storedZoneId;
        return isValidZoneId(currentDeviceZoneId) ? currentDeviceZoneId : "UTC";
    }

    public static TimeZone zone(String id) {
        return TimeZone.getTimeZone(isValidZoneId(id) ? id : "UTC");
    }

    public static String fixedOffsetZoneId(int offsetMinutes) {
        if (offsetMinutes < -18 * 60 || offsetMinutes > 18 * 60) return "UTC";
        if (offsetMinutes == 0) return "UTC";
        final char sign = offsetMinutes < 0 ? '-' : '+';
        final int abs = Math.abs(offsetMinutes);
        return String.format(Locale.US, "GMT%c%02d:%02d", sign, abs / 60, abs % 60);
    }

    public static int offsetMinutes(String zoneId, long unixSec) {
        return zone(zoneId).getOffset(unixSec * 1000L) / 60_000;
    }

    public static String dayKey(long unixSec, String zoneId) {
        final Calendar c = Calendar.getInstance(zone(zoneId));
        c.setTimeInMillis(unixSec * 1000L);
        return String.format(Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    public static int[] yearBounds(int year, String zoneId, long nowSec) {
        if (year <= 0) return new int[]{1, (int) Math.min(Integer.MAX_VALUE, nowSec + 86_400L)};
        final Calendar c = Calendar.getInstance(zone(zoneId));
        c.clear();
        c.set(year, Calendar.JANUARY, 1, 0, 0, 0);
        final long min = Math.max(1L, c.getTimeInMillis() / 1000L);
        c.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
        final long max = c.getTimeInMillis() / 1000L - 1L;
        return new int[]{(int) Math.min(Integer.MAX_VALUE, min), (int) Math.min(Integer.MAX_VALUE, max)};
    }

    public static boolean isCurrentYear(int year, String zoneId, long nowSec) {
        if (year <= 0) return false;
        final Calendar c = Calendar.getInstance(zone(zoneId));
        c.setTimeInMillis(nowSec * 1000L);
        return c.get(Calendar.YEAR) == year;
    }

    public static Inference infer(boolean hasLegacyData, String deviceZoneId, List<Sample> samples) {
        final String device = isValidZoneId(deviceZoneId) ? deviceZoneId : "UTC";
        if (!hasLegacyData) return new Inference(device, false, false);
        final List<Sample> safe = samples != null ? samples : Collections.<Sample>emptyList();
        if (safe.isEmpty()) return new Inference(device, true, false);
        boolean matchesDevice = true, singleOffset = true;
        final int firstOffset = safe.get(0).offsetMinutes;
        for (Sample sample : safe) {
            if (sample == null) continue;
            if (sample.offsetMinutes != firstOffset) singleOffset = false;
            if (offsetMinutes(device, sample.tsUtc) != sample.offsetMinutes) matchesDevice = false;
        }
        if (matchesDevice) return new Inference(device, true, false);
        if (singleOffset) {
            // A fixed offset reproduces every observed legacy UTC+offset pair exactly; DST is not invented.
            return new Inference(fixedOffsetZoneId(firstOffset), true, false);
        }
        // Multiple unfamiliar DST offsets cannot identify an IANA rule set. Keep old stored days intact,
        // lock future scans explicitly, and surface that an authoritative resync is needed for one scale.
        return new Inference(device, true, true);
    }

    public static List<Sample> samples(Sample... values) {
        return values == null ? Collections.<Sample>emptyList() : new ArrayList<>(Arrays.asList(values));
    }
}
