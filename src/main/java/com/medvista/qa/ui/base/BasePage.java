package com.medvista.qa.ui.base;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.medvista.qa.ui.components.PrimeDialogComponent;
import com.medvista.qa.ui.components.PrimeDropdownComponent;
import com.medvista.qa.ui.components.PrimeToastComponent;
import com.medvista.qa.ui.components.SidebarMenuComponent;
import com.medvista.qa.ui.components.TopBarComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.options.WaitUntilState;
import io.qameta.allure.Allure;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Base abstraction for all MedVista Angular 17 + PrimeNG pages.
 * Provides hash-route navigation, spinner synchronization, network-synchronized waits,
 * and shared shell components (TopBar, Sidebar, PrimeToast, PrimeDialog).
 */
public abstract class BasePage {

    protected final Logger log = LogManager.getLogger(getClass());
    protected final Page page;
    protected final EnvironmentConfig env;
    protected final TopBarComponent topBar;
    protected final SidebarMenuComponent sidebar;
    protected final PrimeToastComponent toast;
    protected final PrimeDialogComponent dialog;
    protected final PrimeDropdownComponent dropdown;

    protected BasePage(Page page) {
        this.page = page;
        this.env = ConfigManager.getInstance().environment();
        this.topBar = new TopBarComponent(page);
        this.sidebar = new SidebarMenuComponent(page);
        this.toast = new PrimeToastComponent(page);
        this.dialog = new PrimeDialogComponent(page);
        this.dropdown = new PrimeDropdownComponent(page);
    }

    public void navigateToRoute(String routeKey) {
        String targetUrl = env.routeUrl(routeKey);
        Allure.step("Navigate to route '" + routeKey + "' -> " + targetUrl, () -> {
            page.navigate(targetUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
            waitForAngularSettled();
        });
    }

    public void waitForRouteHash(String hashFragment) {
        if (!page.url().toLowerCase(java.util.Locale.ROOT)
                .contains(hashFragment.toLowerCase(java.util.Locale.ROOT))) {
            page.waitForFunction(
                    "fragment => window.location.href.toLowerCase().includes(fragment.toLowerCase())",
                    hashFragment);
        }
        waitForAngularSettled();
    }

    public void waitForAngularSettled() {
        Locator spinner = page.locator(".p-progress-spinner, .p-datatable-loading-overlay, .layout-preloader");
        try {
            if (spinner.count() > 0 && spinner.first().isVisible()) {
                spinner.first().waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.HIDDEN)
                        .setTimeout(ConfigManager.getInstance().framework().getDefaultTimeoutMs()));
            }
        } catch (Exception e) {
            log.debug("Spinner wait ignored: {}", e.getMessage());
        }
    }

    /**
     * Executes a UI action while waiting synchronously for a matching backend response.
     */
    public Response runAndWaitForApi(String pathFragment, Runnable uiAction) {
        return page.waitForResponse(
                response -> response.url().contains(pathFragment),
                uiAction);
    }

    protected void fillFormControl(String formControlName, String value) {
        Locator input = page.locator("[formcontrolname='" + formControlName + "']");
        input.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        input.fill(value);
    }

    protected void clickButtonByName(String buttonName) {
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(buttonName).setExact(false))
                .first()
                .click();
    }

    public TopBarComponent topBar() {
        return topBar;
    }

    public SidebarMenuComponent sidebar() {
        return sidebar;
    }

    public PrimeToastComponent toast() {
        return toast;
    }

    public PrimeDialogComponent dialog() {
        return dialog;
    }

    public PrimeDropdownComponent dropdown() {
        return dropdown;
    }

    public String currentUrl() {
        return page.url();
    }

    public Page page() {
        return page;
    }
}
