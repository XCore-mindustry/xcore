package org.xcore.plugin.localization;

import java.io.IOException;

/**
 * @param providerDown the provider itself did not work (no connection, no answer in time, rate limit,
 *                     server error, rejected key), so it would fail for any other text as well
 */
public record TranslationFailure(String providerName, String reason, Throwable cause, boolean providerDown) {

    public static TranslationFailure unavailable(String providerName, String reason) {
        return new TranslationFailure(providerName, reason, null, false);
    }

    public static TranslationFailure down(String providerName, String reason) {
        return new TranslationFailure(providerName, reason, null, true);
    }

    /** 400, 413 and 422 are about this one text; every other error status is about the provider. */
    public static TranslationFailure http(String providerName, int statusCode) {
        boolean aboutTheText = statusCode == 400 || statusCode == 413 || statusCode == 422;
        return new TranslationFailure(providerName, "translation request failed (HTTP %d)".formatted(statusCode),
                null, !aboutTheText);
    }

    public static TranslationFailure failed(String providerName, Throwable cause) {
        String reason = cause == null ? "unknown" : cause.getMessage();
        return new TranslationFailure(providerName, reason, cause, cause instanceof IOException);
    }
}
