package com.medvista.qa.ui.components;

import com.medvista.qa.ui.base.BaseComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * Encapsulates &lt;app-sidebar&gt; / &lt;app-menu&gt; navigation with "Search Menus" filtering.
 */
public class SidebarMenuComponent extends BaseComponent {

    public SidebarMenuComponent(Page page) {
        super(page, page.locator("app-sidebar, app-menu").first());
    }

    public void filterAndClickMenuItem(String menuText) {
        Locator searchBox = page.getByPlaceholder("Search Menus");
        if (searchBox.count() > 0 && searchBox.first().isVisible()) {
            searchBox.first().fill(menuText);
        }
        Locator link = root.locator("a").filter(new Locator.FilterOptions().setHasText(menuText)).first();
        link.click();
    }

    public boolean hasMenuText(String menuText) {
        return root.locator("a, span").filter(new Locator.FilterOptions().setHasText(menuText)).count() > 0;
    }

    /**
     * Prevents the hover/expanded left drawer sidebar from intercepting clicks on frozen left-edge
     * p-table Action columns (observed on Nursing Dashboard, Discharge Initiated, Sign Off, and Open Bills).
     */
    public void ensureCollapsedAndMovePointerClear() {
        page.mouse().move(900, 360);
        page.waitForTimeout(300);
        Locator menuToggle = page.locator("app-topbar a.layout-menu-button").first();
        Locator expandedSidebar = page.locator(".layout-sidebar");
        if (expandedSidebar.count() > 0 && expandedSidebar.first().isVisible()) {
            double width = expandedSidebar.first().boundingBox() != null
                    ? expandedSidebar.first().boundingBox().width : 0;
            if (width > 120) {
                if (menuToggle.isVisible()) {
                    menuToggle.click();
                } else {
                    Locator sidebarBtn = page.locator("app-sidebar button").first();
                    if (sidebarBtn.isVisible()) {
                        sidebarBtn.click();
                    }
                }
                page.mouse().move(900, 360);
            }
        }
    }
}
