package com.medvista.qa.core;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.medvista.qa.config.FrameworkConfig;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Writes non-sensitive runtime metadata into {@code target/allure-results/environment.properties}
 * once per JVM execution so consolidated Allure reports display Environment, Base URL, Browser,
 * Headless mode, Execution mode, and OS/Java details.
 */
public final class AllureEnvironmentWriter {

    private static final Logger LOG = LogManager.getLogger(AllureEnvironmentWriter.class);
    private static final AtomicBoolean WRITTEN = new AtomicBoolean(false);

    private AllureEnvironmentWriter() {
    }

    public static void writeOnce() {
        if (!WRITTEN.compareAndSet(false, true)) {
            return;
        }
        try {
            ConfigManager cfg = ConfigManager.getInstance();
            FrameworkConfig fw = cfg.framework();
            EnvironmentConfig env = cfg.environment();

            String resultsDir = System.getProperty("allure.results.directory", "target/allure-results");
            Path envFile = Paths.get(resultsDir, "environment.properties");
            if (envFile.getParent() != null) {
                Files.createDirectories(envFile.getParent());
            }

            Properties props = new Properties();
            props.setProperty("Environment", env.getName().toUpperCase());
            props.setProperty("Base.URL", env.getBaseUrl());
            props.setProperty("Site", env.getSiteName() + " (siteId=" + env.getSiteId() + ")");
            props.setProperty("Browser", fw.getBrowser());
            props.setProperty("Headless", String.valueOf(fw.isHeadless()));
            props.setProperty("Allow.Mutations", String.valueOf(cfg.isMutationsAllowed()));
            props.setProperty("Suite.XML", System.getProperty("suiteXmlFile", "JUnit5-Default"));
            props.setProperty("Execution.Mode", System.getProperty("executionMode", "SEQUENTIAL"));
            props.setProperty("Java.Version", System.getProperty("java.version", "unknown"));
            props.setProperty("OS", System.getProperty("os.name", "unknown"));

            try (OutputStream out = Files.newOutputStream(envFile)) {
                props.store(out, "MedVista QA Automation Runtime Environment");
            }
        } catch (IOException e) {
            LOG.warn("Could not write Allure environment.properties: {}", e.getMessage());
        }
    }
}
