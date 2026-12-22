package com.medvista.qa.ui.components;

import com.medvista.qa.ui.base.BaseComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/**
 * Encapsulates MedVista's global &lt;app-topbar&gt; shell:
 * sidebar toggle, breadcrumb, top search chip bar, user profile modal, cache clear, and logout.
 */
public class TopBarComponent extends BaseComponent {

    public TopBarComponent(Page page) {
        super(page, page.locator("app-topbar"));
    }

    public void toggleSidebar() {
        root.locator("a.layout-menu-button").click();
    }

    public String breadcrumbText() {
        Locator bc = root.locator("app-breadcrumb");
        return bc.count() > 0 ? bc.innerText().trim() : "";
    }

    public void openAppLauncher() {
        root.locator(".layout-topbar-action-item, i.pi-th-large").first().click();
    }

    public void openUserProfileModal() {
        root.locator("div.flex.container.cursor-pointer.ml-3").first().click();
    }

    public String displayedUserName() {
        return root.locator("div.flex.container.cursor-pointer.ml-3").first().innerText().trim();
    }

    public void searchTopFilter(String query) {
        Locator input = root.locator("input[type='text']").first();
        input.click();
        input.fill(query);
        page.keyboard().press("Enter");
        Locator iconSearch = root.locator("span.custom-button i.pi-search, button[aria-label='Search']").first();
        if (iconSearch.count() > 0 && iconSearch.isVisible()) {
            iconSearch.click();
        }
    }

    public void logoutViaProfileModal() {
        openUserProfileModal();
        Locator iconLogout = page.locator(
                "button:visible:has(.pi-sign-out), button:visible:has(.pi-power-off), "
                        + "button:visible[ptooltip*='Logout'], button:visible[aria-label*='Logout']");
        if (iconLogout.count() > 0) {
            iconLogout.last().click();
        } else {
            Locator overlay = page.locator(".p-overlaypanel:visible, .p-dialog:visible, [role='dialog']:visible").last();
            overlay.waitFor(new Locator.WaitForOptions().setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE));
            overlay.locator("button:visible:not(.p-dropdown-trigger)").last().click();
        }
        page.waitForURL(url -> url.contains("/auth/login"));
    }
}
