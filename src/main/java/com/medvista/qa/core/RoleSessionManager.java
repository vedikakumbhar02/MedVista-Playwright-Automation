package com.medvista.qa.core;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.UserRole;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;

/**
 * Manages role-isolated Playwright storage states and seamless role switching during
 * multi-actor hospital journeys (Front Desk -> Nurse -> Doctor -> Billing).
 */
public final class RoleSessionManager {

    private static final Logger LOG = LogManager.getLogger(RoleSessionManager.class);

    private RoleSessionManager() {
    }

    public static Path storageStatePathFor(UserRole role) {
        ConfigManager cfg = ConfigManager.getInstance();
        String threadSuffix = "PARALLEL".equalsIgnoreCase(System.getProperty("executionMode", ""))
                || Boolean.parseBoolean(System.getProperty("junit.jupiter.execution.parallel.enabled", "false"))
                ? "-t" + Thread.currentThread().getId()
                : "";
        return Paths.get(cfg.framework().getStorageStateDir(),
                cfg.environment().getName() + "-" + role.name().toLowerCase() + threadSuffix + ".json");
    }

    public static synchronized void saveCurrentStorageState(UserRole role) {
        Path path = storageStatePathFor(role);
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            PlaywrightManager.getContext().storageState(new BrowserContext.StorageStateOptions().setPath(path));
            LOG.info("Saved storage state for role '{}' to {}", role, path);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to persist storage state for role " + role, e);
        }
    }

    /**
     * Switches the active BrowserContext to the given role using cached storageState if available,
     * or executes the provided UI login action and caches the resulting state.
     */
    public static Page switchToRole(UserRole role, Consumer<Page> uiLoginFallback) {
        Path stateFile = storageStatePathFor(role);
        if (Files.exists(stateFile)) {
            LOG.debug("Reusing cached storage state for role {}", role);
            Page page = PlaywrightManager.initSession(stateFile);
            page.navigate(ConfigManager.getInstance().environment().routeUrl("home"),
                    new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
            try {
                page.locator("app-home, input#username").first()
                        .waitFor(new Locator.WaitForOptions().setTimeout(8_000));
            } catch (Exception ignored) {
                // Fall through to URL inspection
            }
            if (!page.url().contains("/auth/login")) {
                return page;
            }
            LOG.info("Cached storage state expired for role {}; re-authenticating via UI.", role);
        }
        Page page = PlaywrightManager.initSession();
        uiLoginFallback.accept(page);
        saveCurrentStorageState(role);
        return page;
    }

    public static void clearCachedState(UserRole role) {
        try {
            Files.deleteIfExists(storageStatePathFor(role));
        } catch (IOException e) {
            LOG.warn("Could not delete cached storage state for role {}", role, e);
        }
    }
}
