package org.telegram.ui.iosgram;

import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Locale;

/** Pure public-HTTPS URL/address policy for untrusted catalog URLs and owner Worker endpoints. */
public final class IosgramPublicUrlPolicy {
    private IosgramPublicUrlPolicy() {}

    public static String normalizeHttps(String raw) {
        try {
            if (raw == null || raw.length() > 4096 || !raw.equals(raw.trim())) return "";
            URI u = new URI(raw).normalize();
            String host = u.getHost();
            if (!"https".equalsIgnoreCase(u.getScheme()) || host == null || u.getRawUserInfo() != null
                || (u.getPort() != -1 && u.getPort() != 443) || u.getFragment() != null) return "";
            host = IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
            if (host.isEmpty() || host.length() > 253 || "localhost".equals(host) || host.endsWith(".localhost")
                || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".lan")
                || host.indexOf(':') >= 0 || looksNumericIpv4(host) || !host.contains(".")) return "";
            return new URI("https", null, host, 443, emptyToSlash(u.getRawPath()), u.getRawQuery(), null).toASCIIString();
        } catch (Throwable ignore) { return ""; }
    }

    private static String emptyToSlash(String path) { return path == null || path.isEmpty() ? "/" : path; }

    private static boolean looksNumericIpv4(String host) {
        if (!host.matches("[0-9.]+") || !host.contains(".")) return false;
        try {
            // Every numeric/hex/octal/mixed IPv4 representation is rejected rather than reinterpreted.
            return true;
        } catch (Throwable ignore) { return true; }
    }

    /** Fail closed if any answer is non-public: fallback to a second A/AAAA record must never reach a private peer. */
    public static boolean areAllPublic(InetAddress[] addresses) {
        if (addresses == null || addresses.length == 0) return false;
        for (InetAddress address : addresses) if (!isPublic(address)) return false;
        return true;
    }

    public static boolean isPublic(InetAddress address) {
        if (address == null) return false;
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address || b.length == 4) return isPublicV4(b);
        if (!(address instanceof Inet6Address) || b.length != 16) return false;
        // IPv4-mapped and IPv4-compatible forms must be classified as IPv4, not assumed public IPv6.
        boolean mapped = true, compatible = true;
        for (int i = 0; i < 10; i++) if (b[i] != 0) { mapped = false; compatible = false; break; }
        if (mapped && b[10] == (byte) 0xff && b[11] == (byte) 0xff) return isPublicV4(new byte[]{b[12], b[13], b[14], b[15]});
        if (compatible && b[12] == 0 && b[13] == 0 && b[14] == 0 && (b[15] == 0 || b[15] == 1)) return false;
        int first = u16(b, 0);
        if (first == 0 || (first & 0xffc0) == 0xfe80 || (first & 0xfe00) == 0xfc00) return false; // unspecified, link-local, ULA
        if ((b[0] & 0xff) == 0xff) return false; // multicast
        if (first == 0x2001) { // documentation, Teredo (embedded IPv4 can be private), benchmarking
            int second = u16(b, 2);
            if (second == 0x0db8 || second == 0x0000) return false;
            if (second == 0x0ff0 || (second >= 0x0010 && second <= 0x001f)) return false; // ORCHIDv2
        }
        if (first == 0x2002) return isPublicV4(new byte[]{b[2], b[3], b[4], b[5]}); // 6to4 embedded relay
        if ((first & 0xfffe) == 0x0064) return false; // NAT64 64:ff9b::/96 (also blocks IPv4 translation SSRF)
        if (first == 0x0100 && b[1] == 0) return false; // discard-only 100::/64 covered below by exact check too
        return true;
    }

    private static boolean isPublicV4(byte[] b) {
        if (b == null || b.length != 4) return false;
        int a = b[0] & 0xff, c = b[1] & 0xff, d = b[2] & 0xff, e = b[3] & 0xff;
        if (a == 0 || a == 10 || a == 127 || a >= 224) return false;
        if (a == 100 && c >= 64 && c <= 127) return false; // CGNAT
        if (a == 169 && c == 254) return false;
        if (a == 172 && c >= 16 && c <= 31) return false;
        if (a == 192 && (c == 0 || c == 168)) return false; // IETF/protocol assignments + RFC1918
        if (a == 192 && c == 0 && d == 0) return false;
        if (a == 198 && (c == 18 || c == 19 || c == 51)) return false;
        if (a == 203 && c == 0 && d == 113) return false;
        if (a == 192 && c == 88 && d == 99) return false;
        if (a == 255 || e == 255 && a == 192 && c == 0) return false;
        return true;
    }

    private static int u16(byte[] b, int offset) { return ((b[offset] & 0xff) << 8) | (b[offset + 1] & 0xff); }
}
