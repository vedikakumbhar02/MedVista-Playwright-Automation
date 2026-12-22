package com.medvista.qa.ui.pages.home;

import com.medvista.qa.ui.base.BasePage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import io.qameta.allure.Allure;

import java.util.ArrayList;
import java.util.List;

/**
 * Page Object for the MedVista Application Launcher (#/home).
 */
public class HomeLauncherPage extends BasePage {

    private final Locator appHomeRoot;
    private final Locator showMoreButton;

    public HomeLauncherPage(Page page) {
        super(page);
        this.appHomeRoot = page.locator("app-home");
        this.showMoreButton = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Show more").setExact(false));
    }

    public HomeLauncherPage waitUntilLoaded() {
        appHomeRoot.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        Locator firstTileOrToggle = appHomeRoot.locator("button, span, div, h4, h5")
                .filter(new Locator.FilterOptions().setHasText(
                        java.util.regex.Pattern.compile("Front Desk Management|Admission, Discharge|Show more")))
                .first();
        firstTileOrToggle.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        waitForAngularSettled();
        return this;
    }

    public HomeLauncherPage expandAllTilesIfCollapsed() {
        if (showMoreButton.count() > 0 && showMoreButton.first().isVisible()) {
            showMoreButton.first().click();
            waitForAngularSettled();
        }
        return this;
    }

    public List<String> visibleModuleTileTitles() {
        waitUntilLoaded();
        expandAllTilesIfCollapsed();
        Locator tiles = appHomeRoot.locator("h2, h3, h4, h5, .card-title, .module-title, span.font-semibold, div.font-semibold");
        List<String> titles = new ArrayList<>();
        int count = tiles.count();
        for (int i = 0; i < count; i++) {
            String txt = tiles.nth(i).innerText().trim();
            if (!txt.isEmpty() && !txt.equalsIgnoreCase("Show more") && !txt.equalsIgnoreCase("Show less")) {
                titles.add(txt);
            }
        }
        return titles;
    }

    public boolean isModuleTileVisible(String moduleName) {
        waitUntilLoaded();
        expandAllTilesIfCollapsed();
        Locator tile = appHomeRoot.getByText(moduleName, new Locator.GetByTextOptions().setExact(false));
        return tile.count() > 0 && tile.first().isVisible();
    }

    public void openModuleTile(String moduleName) {
        Allure.step("Open module tile: " + moduleName, () -> {
            waitUntilLoaded();
            expandAllTilesIfCollapsed();
            appHomeRoot.getByText(moduleName, new Locator.GetByTextOptions().setExact(false)).first().click();
            waitForAngularSettled();
        });
    }
}
