package org.xcore.plugin.security.alts;

import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlSecretsConfig;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Turns USIDs and addresses into the keys the ledger stores: a keyed HMAC-SHA256, so a copy of the
 * database reveals neither IPs nor USIDs (a USID is what the game checks its admin list with).
 * Matching needs only equality, so nothing is lost by not keeping the values themselves.
 *
 * <p>A key reads {@code <kid>:<base64url of 16 bytes>}; {@code kid} names the secret, so keys made
 * with an older secret are visibly different and never match.</p>
 */
@Singleton
public class IdentityKeys {
    static final int MIN_SECRET_LENGTH = 16;
    private static final String ALGORITHM = "HmacSHA256";

    private final byte @Nullable [] secret;
    private final String kid;

    public IdentityKeys(TomlSecretsConfig secrets) {
        String configured = secrets.moderation.alts.key == null ? "" : secrets.moderation.alts.key.trim();
        if (configured.length() < MIN_SECRET_LENGTH) {
            this.secret = null;
            this.kid = "";
        } else {
            this.secret = configured.getBytes(StandardCharsets.UTF_8);
            this.kid = kidOf(this.secret);
        }
    }

    /** Whether a usable secret is configured. Without one the ledger stays off. */
    public boolean available() {
        return secret != null;
    }

    /** Names the secret in use, for {@code alts status}. */
    public String kid() {
        return kid;
    }

    /** The keys of one connection. Any of them is {@code null} when the value says nothing. */
    public Keys of(@Nullable String usid, @Nullable String ip) {
        String address = IpNetworks.address(ip);
        String network = IpNetworks.network(ip);
        return new Keys(
                usid == null || usid.isBlank() ? null : hash("device", usid),
                address == null ? null : hash("ip", address),
                network == null ? null : hash("net", network));
    }

    /** The key of an address typed by staff, to look the ledger up with. */
    public @Nullable String ipKey(@Nullable String ip) {
        String address = IpNetworks.address(ip);
        return address == null ? null : hash("ip", address);
    }

    String hash(String kind, String canonical) {
        if (secret == null) {
            throw new IllegalStateException("The connection ledger has no key");
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            mac.update(kind.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            byte[] digest = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
            return kid + ":" + Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(digest, 16));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }

    private static String kidOf(byte[] secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret);
            return HexFormat.of().formatHex(digest, 0, 2);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** The keys of one connection: the device (USID), the address and the network around it. */
    public record Keys(@Nullable String device, @Nullable String ip, @Nullable String net) {
    }
}
