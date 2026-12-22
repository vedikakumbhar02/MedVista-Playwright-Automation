package com.medvista.qa.extensions;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.flows.AuthFlow;
import com.microsoft.playwright.Page;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Base test class attaching Playwright lifecycle, Allure failure diagnostics,
 * credential guards, and mutation guards to every JUnit 5 test class.
 */
@ExtendWith({
        PlaywrightExtension.class,
        RoleCredentialsCondition.class,
        MutationGuardCondition.class
})
public abstract class BaseTest {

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
}
