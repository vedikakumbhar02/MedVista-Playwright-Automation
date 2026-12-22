package com.medvista.qa.testng;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.AllureEnvironmentWriter;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.medvista.qa.flows.AuthFlow;
import com.medvista.qa.security.CredentialProvider;
import com.microsoft.playwright.Page;
import io.qameta.allure.Allure;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.ITestResult;
import org.testng.SkipException;
import org.testng.annotations.AfterClass;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Shared TestNG base class providing thread-safe Playwright lifecycle management,
 * Allure environment metadata, failure diagnostics (screenshots, Playwright traces, videos,
 * console/HTTP logs), and credential/mutation safety guards for all centralized module suites.
 */
public abstract class TestNgBaseTest {

    protected final Logger log = LogManager.getLogger(getClass());
    protected final AuthFlow authFlow = new AuthFlow();

    protected ConfigManager config() {
        return ConfigManager.getInstance();
    }

    protected EnvironmentConfig env() {
        return config().environment();
    }

    protected Page newBrowserPage() {
        return PlaywrightManager.initSession();
    }

    protected void requireRoles(UserRole... roles) {
        for (UserRole role : roles) {
            if (CredentialProvider.getOptional(role).isEmpty()) {
                throw new SkipException("Skipping test: missing credentials for role " + role.getDisplayName()
                        + " (" + role.getUsernameEnvKey() + " / " + role.getPasswordEnvKey() + ")");
            }
        }
    }

    protected void requireMutationsAllowed() {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new SkipException("Skipping mutating test: pass -DallowMutations=true (or enable ALLOW_MUTATIONS in Jenkins).");
        }
    }

    @BeforeMethod(alwaysRun = true)
    public void setUpTestNgMethod(Method method) {
        AllureEnvironmentWriter.writeOnce();
        ScenarioContext.reset();
        log.info("Starting TestNG test: {}.{}", getClass().getSimpleName(), method.getName());
    }

    @AfterMethod(alwaysRun = true)
    public void tearDownTestNgMethod(ITestResult result) {
        boolean failed = result.getStatus() == ITestResult.FAILURE;
        String slug = sanitizeSlug(getClass().getSimpleName() + "_" + result.getMethod().getMethodName());
        try {
            if (failed && PlaywrightManager.getContext() != null) {
                try {
                    if (ConfigManager.getInstance().framework().isCaptureScreenshotOnFailure()) {
                        byte[] png = PlaywrightManager.captureScreenshotBytes();
                        if (png.length > 0) {
                            Allure.addAttachment("Failure Screenshot", "image/png",
                                    new ByteArrayInputStream(png), ".png");
                        }
                    }
                } catch (RuntimeException ex) {
                    log.warn("Could not capture failure screenshot for {}: {}", slug, ex.getMessage());
                }
                List<String> consoleErrors = PlaywrightManager.getConsoleErrors();
                if (!consoleErrors.isEmpty()) {
                    Allure.addAttachment("Browser Console Errors", "text/plain", String.join("\n", consoleErrors));
                }
                List<String> failedRequests = PlaywrightManager.getFailedRequests();
                if (!failedRequests.isEmpty()) {
                    Allure.addAttachment("Failed HTTP Responses (>=400)", "text/plain", String.join("\n", failedRequests));
                }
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
            } else if (!failed && videoPath != null
                    && "onFailure".equalsIgnoreCase(ConfigManager.getInstance().framework().getRecordVideo())) {
                Files.deleteIfExists(videoPath);
            }
        } catch (IOException e) {
            log.warn("Failed attaching TestNG diagnostics for {}: {}", slug, e.getMessage());
        } finally {
            PlaywrightManager.closeContext();
            ScenarioContext.reset();
        }
    }

    @AfterClass(alwaysRun = true)
    public void tearDownTestNgClass() {
        PlaywrightManager.shutdownAll();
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
