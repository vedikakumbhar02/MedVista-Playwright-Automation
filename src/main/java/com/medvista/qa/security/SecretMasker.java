package com.medvista.qa.security;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Redacts credentials, bearer tokens, Base64 passwords, and dynamic secrets before
 * messages are written to logs or attached to Allure reports.
 */
public final class SecretMasker {

    private static final String REDACTED = "***REDACTED***";
    private static final Set<String> REGISTERED_SECRETS = ConcurrentHashMap.newKeySet();

    private static final Pattern BEARER_PATTERN =
            Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9\\-._~+/]+=*");
    private static final Pattern PASSWORD_JSON_PATTERN =
            Pattern.compile("(?i)(\"(?:password|access_token|refresh_token|token)\"\\s*:\\s*\")([^\"]+)(\")");

    private SecretMasker() {
    }

    public static void registerSecret(String secret) {
        if (secret != null && secret.trim().length() >= 3) {
            REGISTERED_SECRETS.add(secret.trim());
        }
    }

    public static String mask(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String sanitized = BEARER_PATTERN.matcher(input).replaceAll("$1" + REDACTED);
        sanitized = PASSWORD_JSON_PATTERN.matcher(sanitized).replaceAll("$1" + REDACTED + "$3");
        for (String secret : REGISTERED_SECRETS) {
            if (sanitized.contains(secret)) {
                sanitized = sanitized.replace(secret, REDACTED);
            }
        }
        return sanitized;
    }
}
