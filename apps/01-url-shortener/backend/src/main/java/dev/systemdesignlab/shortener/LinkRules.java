package dev.systemdesignlab.shortener;

import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import java.util.regex.Pattern;

final class LinkRules {
    private static final Pattern ALIAS = Pattern.compile("[A-Za-z0-9_-]{3,40}");
    private LinkRules() {}

    static String destination(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 2048 || raw.chars().anyMatch(Character::isWhitespace))
            throw new IllegalArgumentException("Enter an HTTP or HTTPS URL of at most 2048 characters.");
        try {
            URI uri = URI.create(raw);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null ||
                uri.getUserInfo() != null || uri.getPort() > 65535 || uri.isOpaque())
                throw new IllegalArgumentException();
            return uri.toASCIIString();
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Enter a valid HTTP or HTTPS URL without embedded credentials.");
        }
    }

    static String alias(String raw) {
        if (raw == null || raw.isBlank()) return null;
        if (!ALIAS.matcher(raw).matches())
            throw new IllegalArgumentException("Alias must be 3–40 letters, numbers, underscores or hyphens.");
        return raw;
    }

    static boolean validCode(String code) {
        return code != null && ALIAS.matcher(code).matches();
    }

    static void validateExpiry(Instant expiry, Instant now) {
        if (expiry != null && !expiry.isAfter(now))
            throw new IllegalArgumentException("Expiration must be in the future.");
    }

    static boolean expired(Instant expiry, Instant now) {
        return expiry != null && !expiry.isAfter(now);
    }
}
