package org.xcore.plugin.security.alts;

import org.jspecify.annotations.Nullable;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

/**
 * The canonical forms of an address that the ledger matches on. Pure: no DNS lookups, as only
 * numeric literals are accepted.
 *
 * <ul>
 *   <li>{@link #address}: an IPv4 address as it is, or the /64 of an IPv6 address, since IPv6
 *   privacy extensions change the low half every day.</li>
 *   <li>{@link #network}: the /24 of an IPv4 address or the /48 of an IPv6 one. Private, CGNAT,
 *   loopback and link-local addresses have none: many unrelated players share them.</li>
 * </ul>
 */
public final class IpNetworks {
    private static final Pattern LITERAL = Pattern.compile("[0-9A-Fa-f:.%]+");

    private IpNetworks() {
    }

    /** The exact form to match on, or {@code null} for something that is not an IP literal. */
    public static @Nullable String address(@Nullable String ip) {
        InetAddress parsed = parse(ip);
        if (parsed instanceof Inet4Address v4) {
            return v4.getHostAddress();
        }
        if (parsed instanceof Inet6Address v6) {
            return prefix(v6.getAddress(), 64);
        }
        return null;
    }

    /** The surrounding network to match on, or {@code null} when it says nothing about the player. */
    public static @Nullable String network(@Nullable String ip) {
        InetAddress parsed = parse(ip);
        if (parsed == null || shared(parsed)) {
            return null;
        }
        byte[] bytes = parsed.getAddress();
        if (parsed instanceof Inet4Address) {
            return (bytes[0] & 0xff) + "." + (bytes[1] & 0xff) + "." + (bytes[2] & 0xff) + ".0/24";
        }
        return prefix(bytes, 48);
    }

    /** Parses a numeric address; an IPv4-mapped IPv6 address becomes the IPv4 address it holds. */
    static @Nullable InetAddress parse(@Nullable String ip) {
        if (ip == null) return null;
        String text = ip.trim();
        if (text.startsWith("/")) text = text.substring(1);
        if (text.startsWith("[") && text.endsWith("]")) text = text.substring(1, text.length() - 1);
        int zone = text.indexOf('%');
        if (zone >= 0) text = text.substring(0, zone);
        if (text.isEmpty() || !LITERAL.matcher(text).matches()) return null;
        if (!text.contains(":") && text.chars().filter(c -> c == '.').count() != 3) return null;
        try {
            // Only literals reach here, so getByName does not resolve anything.
            InetAddress address = InetAddress.getByName(text);
            if (address instanceof Inet6Address v6) {
                byte[] b = v6.getAddress();
                boolean mapped = true;
                for (int i = 0; i < 10; i++) mapped &= b[i] == 0;
                mapped &= (b[10] & 0xff) == 0xff && (b[11] & 0xff) == 0xff;
                if (mapped) {
                    return InetAddress.getByAddress(new byte[]{b[12], b[13], b[14], b[15]});
                }
            }
            return address;
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private static boolean shared(InetAddress address) {
        if (address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isAnyLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = b[0] & 0xff;
            int second = b[1] & 0xff;
            // 100.64.0.0/10: carrier-grade NAT, one address for a whole neighbourhood.
            return first == 100 && second >= 64 && second <= 127;
        }
        // fc00::/7: unique local addresses.
        return (b[0] & 0xfe) == 0xfc;
    }

    private static String prefix(byte[] bytes, int bits) {
        StringBuilder out = new StringBuilder();
        for (int group = 0; group < bits / 16; group++) {
            if (group > 0) out.append(':');
            int value = ((bytes[group * 2] & 0xff) << 8) | (bytes[group * 2 + 1] & 0xff);
            out.append(Integer.toHexString(value));
        }
        return out.append("::/").append(bits).toString();
    }
}
