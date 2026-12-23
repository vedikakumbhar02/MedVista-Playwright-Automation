package com.medvista.qa.opflow;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.security.SecretMasker;

import java.util.Locale;

/**
 * Adapter bridging OP Flow configuration keys to the centralized {@link ConfigManager},
 * environment variables, and local .env without storing any hardcoded credentials.
 */
public final class OpFlowConfig {

    private OpFlowConfig() {
    }

    public static String get(String key) {
        if (key == null || key.trim().isEmpty()) {
            return "";
        }
        String k = key.trim();
        ConfigManager cm = ConfigManager.getInstance();

        if ("base.url".equals(k)) {
            return cm.environment().routeUrl("login");
        }
        if ("reports.dir".equals(k)) {
            return cm.resolveSetting("reports.dir", "REPORTS_DIR", "target/opflow-reports");
        }
        if ("browser".equals(k)) {
            return cm.framework().getBrowser();
        }
        if ("headless".equals(k)) {
            return String.valueOf(cm.framework().isHeadless());
        }
        if ("default.timeout.ms".equals(k)) {
            return String.valueOf(cm.framework().getDefaultTimeoutMs());
        }
        if ("navigation.timeout.ms".equals(k)) {
            return String.valueOf(cm.framework().getNavigationTimeoutMs());
        }

        if ("admin.username".equals(k)) {
            return CredentialProvider.getOptional(UserRole.ADMIN)
                    .map(CredentialProvider.Credentials::getUsername)
                    .orElse("");
        }
        if ("admin.password".equals(k)) {
            return CredentialProvider.getOptional(UserRole.ADMIN)
                    .map(CredentialProvider.Credentials::getPassword)
                    .orElse("");
        }

        String envKey = k.toUpperCase(Locale.ROOT).replace('.', '_');
        String val = cm.resolveSetting(k, envKey, "");
        if (!val.isEmpty()) {
            registerIfSecret(k, val);
            return val;
        }

        if ("doctor.username".equals(k)) {
            val = cm.resolveSetting("doctor.username", "MEDVISTA_OPD_DOCTOR_USER",
                    CredentialProvider.getOptional(UserRole.DOCTOR).map(CredentialProvider.Credentials::getUsername).orElse(""));
        } else if ("doctor.password".equals(k)) {
            val = cm.resolveSetting("doctor.password", "MEDVISTA_OPD_DOCTOR_PASS",
                    CredentialProvider.getOptional(UserRole.DOCTOR).map(CredentialProvider.Credentials::getPassword).orElse(""));
        } else if ("doctor.akash.username".equals(k)) {
            val = cm.resolveSetting("doctor.akash.username", "MEDVISTA_AKASH_DOCTOR_USER",
                    CredentialProvider.getOptional(UserRole.DOCTOR).map(CredentialProvider.Credentials::getUsername).orElse(""));
        } else if ("doctor.akash.password".equals(k)) {
            val = cm.resolveSetting("doctor.akash.password", "MEDVISTA_AKASH_DOCTOR_PASS",
                    CredentialProvider.getOptional(UserRole.DOCTOR).map(CredentialProvider.Credentials::getPassword).orElse(""));
        } else if ("service.doctor.username".equals(k)) {
            val = cm.resolveSetting("service.doctor.username", "MEDVISTA_SERVICE_DOCTOR_USER",
                    CredentialProvider.getOptional(UserRole.DOCTOR).map(CredentialProvider.Credentials::getUsername).orElse(""));
        } else if ("service.doctor.password".equals(k)) {
            val = cm.resolveSetting("service.doctor.password", "MEDVISTA_SERVICE_DOCTOR_PASS",
                    CredentialProvider.getOptional(UserRole.DOCTOR).map(CredentialProvider.Credentials::getPassword).orElse(""));
        }

        if (!val.isEmpty()) {
            registerIfSecret(k, val);
        }
        return val;
    }

    public static String getRequired(String key) {
        String value = get(key);
        if (value == null || value.trim().isEmpty()) {
            String envKey = key.toUpperCase(Locale.ROOT).replace('.', '_');
            throw new IllegalStateException("Missing required configuration value for '" + key
                    + "'. Provide -D" + key + "=... or set " + envKey + " in .env.");
        }
        return value;
    }

    public static boolean hasExplicitOverride(String key) {
        String sysVal = System.getProperty(key);
        if (sysVal != null && !sysVal.trim().isEmpty()) {
            return true;
        }
        String envKey = key.toUpperCase(Locale.ROOT).replace('.', '_');
        String envVal = System.getenv(envKey);
        return envVal != null && !envVal.trim().isEmpty();
    }

    public static String getExplicitOverride(String key) {
        String sysVal = System.getProperty(key);
        if (sysVal != null && !sysVal.trim().isEmpty()) {
            return sysVal.trim();
        }
        String envKey = key.toUpperCase(Locale.ROOT).replace('.', '_');
        String envVal = System.getenv(envKey);
        return envVal == null ? "" : envVal.trim();
    }

    public static boolean getBoolean(String key, boolean defaultValue) {
        String val = get(key);
        return val.isEmpty() ? defaultValue : Boolean.parseBoolean(val);
    }

    public static int getInt(String key, int defaultValue) {
        String val = get(key);
        return val.isEmpty() ? defaultValue : Integer.parseInt(val);
    }

    private static void registerIfSecret(String key, String value) {
        String lower = key.toLowerCase(Locale.ROOT);
        if (lower.contains("password") || lower.contains("pass") || lower.contains("secret") || lower.contains("token")) {
            SecretMasker.registerSecret(value);
        }
    }
}
