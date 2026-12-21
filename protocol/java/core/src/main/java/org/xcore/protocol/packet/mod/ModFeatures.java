package org.xcore.protocol.packet.mod;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * What an AdminTools client and an XCore server can do, announced once per connection.
 *
 * <p>The client sends {@link #CLIENT} right after {@code adm_mod_end}; the server answers {@code adm_mod_end} with
 * {@link #SERVER}. Each side uses a feature only if the other announced it. A peer that announced nothing is an older
 * release, so the old wire form stays in use for it. Both packet names are new, and Mindustry ignores packets nobody
 * handles, so older peers are unaffected.
 *
 * <p>Features are lower-case tokens. A reader keeps the tokens it does not know and ignores them: they belong to newer
 * releases.
 */
public final class ModFeatures {
    private ModFeatures() {}

    /** Client to server, right after {@code adm_mod_end}. */
    public static final String CLIENT = "adm_mod_features";
    /** Server to client, in answer to {@code adm_mod_end}. */
    public static final String SERVER = "adm_server_features";

    /**
     * The client's packet readers ignore fields they do not know, so a server may add optional fields to any packet
     * it sends. Without it, a server sends only the fields the oldest strict client knows.
     */
    public static final String TOLERANT_READERS = "tolerant-readers";
    /**
     * Server only: {@code take_ban_data} honours {@code "rollback": true} and rolls the target back after the ban
     * succeeds. A server that announced features without it cannot roll back, so the client does not offer it; only a
     * server that announced nothing gets the legacy {@code /rollback} chat command.
     */
    public static final String BAN_ROLLBACK = "ban-rollback";

    public static final int MAX_LENGTH = 1024;
    private static final Pattern TOKEN = Pattern.compile("[a-z0-9][a-z0-9.-]{0,63}");

    public static String encode(Collection<String> features) {
        return String.join(",", new TreeSet<>(features));
    }

    /** The valid tokens in {@code text}. Anything malformed or oversized announces nothing rather than failing. */
    public static Set<String> decode(String text) {
        var result = new TreeSet<String>();
        if (text == null || text.length() > MAX_LENGTH) return Set.of();
        for (String token : text.split(",", -1)) {
            String feature = token.trim();
            if (TOKEN.matcher(feature).matches()) result.add(feature);
        }
        return Set.copyOf(result);
    }
}
