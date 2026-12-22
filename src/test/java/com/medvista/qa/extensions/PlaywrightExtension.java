package com.medvista.qa.extensions;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.microsoft.playwright.Page;
import io.qameta.allure.Allure;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * JUnit 5 extension managing Playwright lifecycle and attaching failure diagnostics
 * (full-page screenshot, Playwright Trace ZIP, Video recording, console errors, failed API responses)
 * to Allure Reports.
 */
public class PlaywrightExtension implements BeforeEachCallback, AfterEachCallback, AfterAllCallback {

    private static final Logger LOG = LogManager.getLogger(PlaywrightExtension.class);

    @Override
    public void beforeEach(ExtensionContext context) {
        com.medvista.qa.core.AllureEnvironmentWriter.writeOnce();
        ScenarioContext.reset();
        LOG.info("Starting test: {}", context.getDisplayName());
    }

    @Override
    public void afterEach(ExtensionContext context) {
        boolean failed = context.getExecutionException().isPresent();
        String slug = sanitizeSlug(context.getRequiredTestClass().getSimpleName()
                + "_" + context.getRequiredTestMethod().getName());

        try {
            if (failed && PlaywrightManager.getContext() != null) {
                try {
                    attachFailureScreenshot();
                } catch (RuntimeException screenshotEx) {
                    LOG.warn("Could not capture failure screenshot for {}: {}", slug, screenshotEx.getMessage());
                }
                attachDiagnosticsLogs();
            }
            Path tracePath = PlaywrightManager.stopAndSaveTraceIfNeeded(slug, failed);
            if (tracePath != null && Files.exists(tracePath)) {
                Allure.addAttachment("Playwright Trace (" + slug + ".zip)",
                        "application/zip", Files.newInputStream(tracePath), ".zip");
            }
            Path videoPath = resolveVideoPath();
            PlaywrightManager.closeContext();
            if (failed && videoPath != null && Files.exists(videoPath)) {
                Allure.addAttachment("Failure Video", "video/webm", Files.newInputStream(videoPath), ".webm");
            } else if (!failed && videoPath != null && "onFailure".equalsIgnoreCase(ConfigManager.getInstance().framework().getRecordVideo())) {
                Files.deleteIfExists(videoPath);
            }
        } catch (IOException e) {
            LOG.warn("Failed attaching Playwright diagnostics for test {}", slug, e);
        } finally {
            PlaywrightManager.closeContext();
            ScenarioContext.reset();
        }
    }

    @Override
    public void afterAll(ExtensionContext context) {
        PlaywrightManager.shutdownAll();
    }

    private void attachFailureScreenshot() {
        if (!ConfigManager.getInstance().framework().isCaptureScreenshotOnFailure()) {
            return;
        }
        byte[] png = PlaywrightManager.captureScreenshotBytes();
        if (png.length > 0) {
            Allure.addAttachment("Failure Screenshot", "image/png", new ByteArrayInputStream(png), ".png");
        }
    }

    private void attachDiagnosticsLogs() {
        List<String> consoleErrors = PlaywrightManager.getConsoleErrors();
        if (!consoleErrors.isEmpty()) {
            Allure.addAttachment("Browser Console Errors", "text/plain", String.join("\n", consoleErrors));
        }
        List<String> failedRequests = PlaywrightManager.getFailedRequests();
        if (!failedRequests.isEmpty()) {
            Allure.addAttachment("Failed HTTP Responses (>=400)", "text/plain", String.join("\n", failedRequests));
        }
    }

    private Path resolveVideoPath() {
        try {
            if (PlaywrightManager.getContext() != null) {
                Page page = PlaywrightManager.getPage();
                if (page.video() != null) {
                    return page.video().path();
                }
            }
        } catch (Exception ignored) {
            // No active page video
        }
        return null;
    }

    private static String sanitizeSlug(String raw) {
        return raw.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
