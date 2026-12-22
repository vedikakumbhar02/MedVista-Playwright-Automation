package com.medvista.qa.security;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.UserRole;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

/**
 * Resolves role credentials strictly from environment variables, .env, or JVM system properties.
 * Automatically registers loaded secrets (and their Base64 form) with {@link SecretMasker}.
 */
public final class CredentialProvider {

    private CredentialProvider() {
    }

    public static Credentials getRequired(UserRole role) {
        return getOptional(role).orElseThrow(() -> new IllegalStateException(
                String.format("Missing credentials for role '%s'. Set environment variables %s and %s (or configure .env).",
                        role.getDisplayName(), role.getUsernameEnvKey(), role.getPasswordEnvKey())));
    }

    public static Optional<Credentials> getOptional(UserRole role) {
        ConfigManager cfg = ConfigManager.getInstance();
        String username = cfg.resolveSetting(role.getUsernameEnvKey(), role.getUsernameEnvKey(), null);
        String password = cfg.resolveSetting(role.getPasswordEnvKey(), role.getPasswordEnvKey(), null);

        if (username == null || username.isEmpty() || password == null || password.isEmpty()) {
            return Optional.empty();
        }

        String b64 = Base64.getEncoder().encodeToString(password.getBytes(StandardCharsets.UTF_8));
        SecretMasker.registerSecret(password);
        SecretMasker.registerSecret(b64);
        return Optional.of(new Credentials(role, username, password, b64));
    }

    public static final class Credentials {
        private final UserRole role;
        private final String username;
        private final String password;
        private final String passwordBase64;

        public Credentials(UserRole role, String username, String password, String passwordBase64) {
            this.role = role;
            this.username = username;
            this.password = password;
            this.passwordBase64 = passwordBase64;
        }

        public UserRole getRole() {
            return role;
        }

        public String getUsername() {
            return username;
        }

        public String getPassword() {
            return password;
        }

        public String getPasswordBase64() {
            return passwordBase64;
        }

        @Override
        public String toString() {
            return "Credentials{role=" + role + ", username='" + username + "', password='***REDACTED***'}";
        }
    }
}
