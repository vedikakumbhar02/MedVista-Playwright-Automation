package com.medvista.qa.core;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.FrameworkConfig;
import com.medvista.qa.security.SecretMasker;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.Tracing;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thread-safe Playwright lifecycle manager providing isolated Browser, BrowserContext, and Page
 * instances per JUnit 5 test thread, along with tracing, video, console, and HTTP error capture.
 */
public final class PlaywrightManager {

    private static final Logger LOG = LogManager.getLogger(PlaywrightManager.class);

    private static final ThreadLocal<Playwright> PLAYWRIGHT_TL = new ThreadLocal<>();
    private static final ThreadLocal<Browser> BROWSER_TL = new ThreadLocal<>();
    private static final ThreadLocal<BrowserContext> CONTEXT_TL = new ThreadLocal<>();
    private static final ThreadLocal<Page> PAGE_TL = new ThreadLocal<>();
    private static final ThreadLocal<List<String>> CONSOLE_ERRORS_TL = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<String>> FAILED_REQUESTS_TL = ThreadLocal.withInitial(ArrayList::new);

    private PlaywrightManager() {
    }

    public static void initBrowserOnly() {
        if (PLAYWRIGHT_TL.get() == null) {
            Playwright playwright = Playwright.create(new Playwright.CreateOptions()
                    .setEnv(java.util.Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
            PLAYWRIGHT_TL.set(playwright);
            Browser browser = BrowserFactory.launch(playwright, ConfigManager.getInstance().framework());
            BROWSER_TL.set(browser);
        }
    }

    public static Page initSession() {
        return initSession(null);
    }

    public static Page initSession(Path storageStatePath) {
        initBrowserOnly();
        closeContext();

        FrameworkConfig cfg = ConfigManager.getInstance().framework();
        Browser.NewContextOptions contextOptions = new Browser.NewContextOptions()
                .setViewportSize(cfg.getViewportWidth(), cfg.getViewportHeight())
                .setAcceptDownloads(true);

        if (storageStatePath != null && Files.exists(storageStatePath)) {
            contextOptions.setStorageStatePath(storageStatePath);
        }

        if ("always".equalsIgnoreCase(cfg.getRecordVideo()) || "onFailure".equalsIgnoreCase(cfg.getRecordVideo())) {
            Path videoDir = Paths.get(cfg.getArtifactsDir(), "videos");
            ensureDirectory(videoDir);
            contextOptions.setRecordVideoDir(videoDir)
                    .setRecordVideoSize(cfg.getViewportWidth(), cfg.getViewportHeight());
        }

        BrowserContext context = BROWSER_TL.get().newContext(contextOptions);
        context.setDefaultTimeout(cfg.getDefaultTimeoutMs());
        context.setDefaultNavigationTimeout(cfg.getNavigationTimeoutMs());

        if (isTracingEnabled(cfg)) {
            context.tracing().start(new Tracing.StartOptions()
                    .setScreenshots(true)
                    .setSnapshots(true)
                    .setSources(true));
        }

        Page page = context.newPage();
        // Prevent external cdn.plot.ly latency from blocking DOMContentLoaded across Angular routes
        context.route("https://cdn.plot.ly/**", route -> route.fulfill(new Route.FulfillOptions()
                .setStatus(200)
                .setContentType("application/javascript")
                .setBody("window.Plotly = window.Plotly || { newPlot: function(){}, react: function(){} };")));
        attachDiagnosticsListeners(page);

        CONTEXT_TL.set(context);
        PAGE_TL.set(page);
        return page;
    }

    public static Playwright getPlaywright() {
        initBrowserOnly();
        return PLAYWRIGHT_TL.get();
    }

    public static Browser getBrowser() {
        initBrowserOnly();
        return BROWSER_TL.get();
    }

    public static BrowserContext getContext() {
        return CONTEXT_TL.get();
    }

    public static Page getPage() {
        Page page = PAGE_TL.get();
        if (page == null) {
            throw new IllegalStateException("No active Playwright Page on current thread. Call initSession() first.");
        }
        return page;
    }

    public static List<String> getConsoleErrors() {
        return Collections.unmodifiableList(CONSOLE_ERRORS_TL.get());
    }

    public static List<String> getFailedRequests() {
        return Collections.unmodifiableList(FAILED_REQUESTS_TL.get());
    }

    public static Path stopAndSaveTraceIfNeeded(String testSlug, boolean failed) {
        BrowserContext context = CONTEXT_TL.get();
        FrameworkConfig cfg = ConfigManager.getInstance().framework();
        if (context == null || !isTracingEnabled(cfg)) {
            return null;
        }
        boolean shouldKeep = "always".equalsIgnoreCase(cfg.getRecordTrace())
                || (failed && "onFailure".equalsIgnoreCase(cfg.getRecordTrace()));
        if (!shouldKeep) {
            context.tracing().stop();
            return null;
        }
        Path tracePath = Paths.get(cfg.getArtifactsDir(), "traces", testSlug + ".zip");
        ensureDirectory(tracePath.getParent());
        context.tracing().stop(new Tracing.StopOptions().setPath(tracePath));
        return tracePath;
    }

    public static byte[] captureScreenshotBytes() {
        Page page = PAGE_TL.get();
        if (page == null || page.isClosed()) {
            return new byte[0];
        }
        return page.screenshot(new Page.ScreenshotOptions().setFullPage(true));
    }

    public static void closeContext() {
        Page page = PAGE_TL.get();
        BrowserContext context = CONTEXT_TL.get();
        if (page != null && !page.isClosed()) {
            try {
                page.close();
            } catch (Exception e) {
                LOG.debug("Ignoring page close exception", e);
            }
        }
        if (context != null) {
            try {
                context.close();
            } catch (Exception e) {
                LOG.debug("Ignoring context close exception", e);
            }
        }
        PAGE_TL.remove();
        CONTEXT_TL.remove();
        CONSOLE_ERRORS_TL.get().clear();
        FAILED_REQUESTS_TL.get().clear();
    }

    public static void shutdownAll() {
        closeContext();
        Browser browser = BROWSER_TL.get();
        if (browser != null) {
            try {
                browser.close();
            } catch (Exception e) {
                LOG.debug("Ignoring browser close exception", e);
            }
            BROWSER_TL.remove();
        }
        Playwright playwright = PLAYWRIGHT_TL.get();
        if (playwright != null) {
            try {
                playwright.close();
            } catch (Exception e) {
                LOG.debug("Ignoring playwright close exception", e);
            }
            PLAYWRIGHT_TL.remove();
        }
        CONSOLE_ERRORS_TL.remove();
        FAILED_REQUESTS_TL.remove();
    }

    private static void attachDiagnosticsListeners(Page page) {
        CONSOLE_ERRORS_TL.get().clear();
        FAILED_REQUESTS_TL.get().clear();

        page.onConsoleMessage(msg -> {
            if ("error".equalsIgnoreCase(msg.type())) {
                CONSOLE_ERRORS_TL.get().add(SecretMasker.mask(msg.text()));
            }
        });
        page.onPageError(err -> CONSOLE_ERRORS_TL.get().add("PAGEERROR: " + SecretMasker.mask(err)));
        page.onResponse(response -> {
            if (response.status() >= 400 && !response.url().contains("vernemq-ws") && !response.url().contains("relay/ws")) {
                FAILED_REQUESTS_TL.get().add(
                        String.format("%d %s %s", response.status(), response.request().method(), response.url()));
            }
        });
    }

    private static boolean isTracingEnabled(FrameworkConfig cfg) {
        return "always".equalsIgnoreCase(cfg.getRecordTrace())
                || "onFailure".equalsIgnoreCase(cfg.getRecordTrace());
    }

    private static void ensureDirectory(Path dir) {
        if (dir != null) {
            try {
                Files.createDirectories(dir);
            } catch (IOException e) {
                throw new IllegalStateException("Unable to create artifacts directory: " + dir, e);
            }
        }
    }
}
