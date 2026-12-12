package org.telegram.ui.iosgram;

/** Pure daily-attempt accounting shared by new variants and cache-miss regeneration. */
public final class IosgramWrappedAiBudget {
    public static final long PERMIT_TTL_MS = 10 * 60_000L;
    private IosgramWrappedAiBudget() {}

    /** Returns the new consumed count, or -1 when today's bounded allowance is exhausted. */
    public static int consume(String localDay, String storedDay, int storedCount, int dailyMax) {
        if (localDay == null || localDay.isEmpty() || dailyMax <= 0) return -1;
        int used = localDay.equals(storedDay) ? Math.max(0, storedCount) : 0;
        return used >= dailyMax ? -1 : used + 1;
    }

    public static boolean permitFresh(long nowMs, long issuedAtMs) {
        return issuedAtMs > 0L && nowMs >= issuedAtMs && nowMs - issuedAtMs <= PERMIT_TTL_MS;
    }
}
