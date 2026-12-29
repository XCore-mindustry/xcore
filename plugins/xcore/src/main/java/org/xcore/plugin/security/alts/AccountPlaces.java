package org.xcore.plugin.security.alts;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Player;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.security.alts.IdentityKeys.Keys;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Tells whether an account is used from a place it is known to play from, by the devices and
 * addresses in the ledger.
 *
 * <p>A place is known when it shares a device, an address or a network with a record the account has
 * had for {@link #SETTLED}, with its very first record, or with a place already known that way.
 * Joining once therefore does not make a place known. With the ledger off, or with no record of the
 * account, every place counts as known.
 */
@Singleton
@RequiredArgsConstructor
public class AccountPlaces {
    /** How long a new place has to be on record before it counts as the account's own. */
    public static final Duration SETTLED = Duration.ofDays(7);

    private final AltsSettings settings;
    private final IdentityKeys keys;
    private final ConnectionRepository connections;

    /** A connection as the game thread saw it. */
    public record Place(String uuid, @Nullable String usid, @Nullable String ip) {
        /** Game thread only. */
        public static Place of(Player player) {
            return new Place(player.uuid(), player.con.usid, player.con.address);
        }
    }

    public enum Verdict {
        KNOWN,
        /** Neither the device nor the address is the account's, as far as this server can tell. */
        NEW_PLACE,
        /** As {@link #NEW_PLACE}, and on this server the account is known by another device. */
        NEW_DEVICE
    }

    /** Whether the account has never been used from this place long enough. Blocking. */
    public boolean unknown(Place place, Instant at) {
        return judge(place, at) != Verdict.KNOWN;
    }

    /** Blocking: one indexed read. */
    public Verdict judge(Place place, Instant at) {
        if (!settings.enabled()) return Verdict.KNOWN;
        return judge(connections.ofAccount(place.uuid()), keys.of(place.usid(), place.ip()), settings.server(), at);
    }

    static Verdict judge(List<ConnectionRecord> records, Keys current, String server, Instant at) {
        if (records.isEmpty() || current.ip() == null) return Verdict.KNOWN;

        List<ConnectionRecord> known = known(records, at);
        boolean otherDevice = false;
        for (ConnectionRecord record : known) {
            if (shares(record, server, current.device(), current.ip(), current.net())) return Verdict.KNOWN;
            otherDevice |= server.equals(record.server()) && record.device() != null;
        }
        return otherDevice && current.device() != null ? Verdict.NEW_DEVICE : Verdict.NEW_PLACE;
    }

    /** The records that show the account's own places. */
    private static List<ConnectionRecord> known(List<ConnectionRecord> records, Instant at) {
        Instant settled = at.minus(SETTLED);
        List<ConnectionRecord> known = new ArrayList<>();
        List<ConnectionRecord> open = new ArrayList<>(records);
        open.removeIf(record -> !record.firstSeen().isAfter(settled) && known.add(record));
        // At the limit older records may have been dropped, so the oldest left need not be the first.
        if (known.isEmpty() && records.size() < ConnectionRepository.MAX_PER_ACCOUNT) {
            ConnectionRecord first = records.stream().min(Comparator.comparing(ConnectionRecord::firstSeen)).orElseThrow();
            known.add(first);
            open.remove(first);
        }
        // A new address of a known device is known, and so is a new device on a known address.
        boolean grown = !known.isEmpty();
        while (grown) {
            grown = open.removeIf(record -> known.stream().anyMatch(own ->
                    shares(own, record.server(), record.device(), record.ip(), record.net())) && known.add(record));
        }
        return known;
    }

    /** USIDs differ per server, so a device says something only about the server it was seen on. */
    private static boolean shares(ConnectionRecord record, String server, @Nullable String device,
                                  @Nullable String ip, @Nullable String net) {
        return (device != null && device.equals(record.device()) && server.equals(record.server()))
                || (ip != null && ip.equals(record.ip()))
                || (net != null && net.equals(record.net()));
    }
}
