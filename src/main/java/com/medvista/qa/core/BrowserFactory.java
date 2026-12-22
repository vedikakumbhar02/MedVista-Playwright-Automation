package com.medvista.qa.core;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import com.medvista.qa.config.FrameworkConfig;

import java.util.Locale;

/**
 * Creates Playwright Browser instances configured via {@link FrameworkConfig}.
 */
public final class BrowserFactory {

    private BrowserFactory() {
    }

    public static Browser launch(Playwright playwright, FrameworkConfig config) {
        BrowserType.LaunchOptions options = new BrowserType.LaunchOptions()
                .setHeadless(config.isHeadless())
                .setSlowMo(config.getSlowMoMs());

        String browserName = config.getBrowser().toLowerCase(Locale.ROOT).trim();
        switch (browserName) {
            case "firefox":
                return playwright.firefox().launch(options);
            case "webkit":
                return playwright.webkit().launch(options);
            case "chrome":
                return playwright.chromium().launch(options.setChannel("chrome"));
            case "msedge":
            case "edge":
                return playwright.chromium().launch(options.setChannel("msedge"));
            case "chromium":
            default:
                return playwright.chromium().launch(options);
        }
    }
}
