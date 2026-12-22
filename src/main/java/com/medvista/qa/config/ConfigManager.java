package com.medvista.qa.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.github.cdimascio.dotenv.Dotenv;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Thread-safe configuration loader combining:
 * 1) Classpath YAML defaults (framework.yml + environments/&lt;env&gt;.yml)
 * 2) Optional local .env file (gitignored)
 * 3) OS environment variables
 * 4) JVM system properties (-Denv=dev, -Dheadless=false, -Dbrowser=chromium, etc.)
 */
public final class ConfigManager {

    private static final Logger LOG = LogManager.getLogger(ConfigManager.class);
    private static final ObjectMapper YAML_MAPPER = new ObjectMapper(new YAMLFactory());
    private static volatile ConfigManager instance;

    private final Dotenv dotenv;
    private final FrameworkConfig framework;
    private final EnvironmentConfig environment;

    private ConfigManager() {
        this.dotenv = Dotenv.configure()
                .ignoreIfMalformed()
                .ignoreIfMissing()
                .load();

        this.framework = loadYaml("config/framework.yml", FrameworkConfig.class);
        applyFrameworkOverrides(this.framework);

        String envName = resolveSetting("env", "MEDVISTA_ENV", framework.getDefaultEnv())
                .toLowerCase(Locale.ROOT);
        String envResource = "config/environments/" + envName + ".yml";
        this.environment = loadYaml(envResource, EnvironmentConfig.class);
        applyEnvironmentOverrides(this.environment);

        LOG.info("Initialized ConfigManager for env='{}', baseUrl='{}', browser='{}', headless={}, allowMutations={}",
                environment.getName(), environment.getBaseUrl(), framework.getBrowser(),
                framework.isHeadless(), isMutationsAllowed());
    }

    public static ConfigManager getInstance() {
        if (instance == null) {
            synchronized (ConfigManager.class) {
                if (instance == null) {
                    instance = new ConfigManager();
                }
            }
        }
        return instance;
    }

    public FrameworkConfig framework() {
        return framework;
    }

    public EnvironmentConfig environment() {
        return environment;
    }

    public boolean isMutationsAllowed() {
        return framework.isAllowMutations() || environment.isAllowDestructiveTests();
    }

    /**
     * Resolves a runtime setting using priority: System property -> OS env -> .env -> fallback.
     */
    public String resolveSetting(String sysPropKey, String envKey, String fallback) {
        if (sysPropKey != null) {
            String sysVal = System.getProperty(sysPropKey);
            if (sysVal != null && !sysVal.trim().isEmpty()) {
                return sysVal.trim();
            }
        }
        if (envKey != null) {
            String envVal = System.getenv(envKey);
            if (envVal != null && !envVal.trim().isEmpty()) {
                return envVal.trim();
            }
            String dotenvVal = dotenv.get(envKey);
            if (dotenvVal != null && !dotenvVal.trim().isEmpty()) {
                return dotenvVal.trim();
            }
        }
        return fallback;
    }

    private void applyFrameworkOverrides(FrameworkConfig cfg) {
        cfg.setBrowser(resolveSetting("browser", "PLAYWRIGHT_BROWSER", cfg.getBrowser()));
        cfg.setHeadless(Boolean.parseBoolean(
                resolveSetting("headless", "PLAYWRIGHT_HEADLESS", String.valueOf(cfg.isHeadless()))));
        cfg.setSlowMoMs(Double.parseDouble(
                resolveSetting("slowMo", "PLAYWRIGHT_SLOW_MO", String.valueOf(cfg.getSlowMoMs()))));
        cfg.setAllowMutations(Boolean.parseBoolean(
                resolveSetting("allowMutations", "MEDVISTA_ALLOW_MUTATIONS", String.valueOf(cfg.isAllowMutations()))));
        cfg.setRecordTrace(resolveSetting("recordTrace", "PLAYWRIGHT_TRACE", cfg.getRecordTrace()));
        cfg.setRecordVideo(resolveSetting("recordVideo", "PLAYWRIGHT_VIDEO", cfg.getRecordVideo()));
    }

    private void applyEnvironmentOverrides(EnvironmentConfig env) {
        env.setBaseUrl(resolveSetting("baseUrl", "MEDVISTA_BASE_URL", env.getBaseUrl()));
        env.setApiBaseUrl(resolveSetting("apiBaseUrl", "MEDVISTA_API_BASE_URL", env.getApiBaseUrl()));
    }

    private static <T> T loadYaml(String resourcePath, Class<T> type) {
        try (InputStream is = ConfigManager.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IllegalStateException("Configuration resource not found on classpath: " + resourcePath);
            }
            return YAML_MAPPER.readValue(is, type);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to parse YAML configuration: " + resourcePath, e);
        }
    }
}
