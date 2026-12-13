package org.telegram.ui.iosgram;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Pure, fsynced SQLite-file backup primitives; WAL checkpointing is enforced by the Store caller. */
public final class IosgramWrappedBackup {
    private static final byte[] HEADER = new byte[]{
        'S', 'Q', 'L', 'i', 't', 'e', ' ', 'f', 'o', 'r', 'm', 'a', 't', ' ', '3', 0
    };

    private IosgramWrappedBackup() {}

    public static String verifiedBackupDigest(File backup, String expectedHex, long expectedLength) {
        if (backup == null || expectedHex == null || !expectedHex.matches("(?i)[0-9a-f]{64}")
            || expectedLength < 100L || !backup.isFile() || backup.length() != expectedLength) return null;
        try {
            final String actual = sha256File(backup);
            return actual.equalsIgnoreCase(expectedHex) ? actual : null;
        } catch (Throwable ignore) {
            return null;
        }
    }

    public static String sha256File(File file) throws Exception {
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        final byte[] buffer = new byte[64 * 1024];
        long total = 0L;
        try (FileInputStream in = new FileInputStream(file)) {
            int n;
            while ((n = in.read(buffer)) >= 0) {
                if (n == 0) continue;
                if (total == 0L) verifyHeader(buffer, n);
                digest.update(buffer, 0, n);
                total += n;
            }
        }
        if (total < 100L) throw new IllegalStateException("sqlite_length");
        return hex(digest.digest());
    }

    public static String copySQLiteBackup(File source, File target) throws Exception {
        if (source == null || target == null || !source.isFile()) throw new IllegalStateException("backup_source");
        final long expectedBytes = source.length();
        if (expectedBytes < 100L) throw new IllegalStateException("backup_length");
        final File tmp = new File(target.getAbsolutePath().replaceFirst("\\.bak$", ".tmp"));
        if (tmp.exists() && !tmp.delete()) throw new IllegalStateException("backup_tmp");
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        final byte[] buffer = new byte[64 * 1024];
        long copied = 0L;
        try (FileInputStream in = new FileInputStream(source); FileOutputStream out = new FileOutputStream(tmp)) {
            int n;
            while ((n = in.read(buffer)) >= 0) {
                if (n == 0) continue;
                if (copied == 0L) verifyHeader(buffer, n);
                out.write(buffer, 0, n);
                digest.update(buffer, 0, n);
                copied += n;
            }
            out.flush();
            out.getFD().sync();
        }
        if (copied != expectedBytes || source.length() != expectedBytes) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IllegalStateException("backup_source_changed");
        }
        // POSIX rename replaces an existing file atomically; keep a portable fallback for JVM hosts.
        if (!tmp.renameTo(target)) {
            if (target.exists() && !target.delete()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                throw new IllegalStateException("backup_replace");
            }
            if (!tmp.renameTo(target)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                throw new IllegalStateException("backup_rename");
            }
        }
        return hex(digest.digest());
    }

    private static void verifyHeader(byte[] bytes, int available) {
        if (available < HEADER.length) throw new IllegalStateException("sqlite_header");
        for (int i = 0; i < HEADER.length; i++) {
            if (bytes[i] != HEADER[i]) throw new IllegalStateException("sqlite_header");
        }
    }

    private static String hex(byte[] bytes) {
        final StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) out.append(String.format(Locale.US, "%02x", b & 0xff));
        return out.toString();
    }
}
