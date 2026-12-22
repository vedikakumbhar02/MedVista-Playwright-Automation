package com.medvista.qa.ui.pages.adt;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * ADT Bed Occupancy &amp; Bed List page (#/adt/dashboard/bed-status/bed-occupancy/bed-category-wise).
 */
public class BedOccupancyPage extends BasePage {

    private final Locator heading;
    private final Locator bedListTab;
    private final Locator bedOccupancyTab;

    public BedOccupancyPage(Page page) {
        super(page);
        this.heading = page.locator(".layout-content, .layout-main, main")
                .getByText("IP/ER/DC Bed View", new Locator.GetByTextOptions().setExact(false)).first();
        this.bedListTab = page.locator("a, button, li, span")
                .filter(new Locator.FilterOptions().setHasText(java.util.regex.Pattern.compile("^\\s*Bed List\\s*$"))).first();
        this.bedOccupancyTab = page.locator("a, button, li, span")
                .filter(new Locator.FilterOptions().setHasText(java.util.regex.Pattern.compile("^\\s*Bed Occupancy\\s*$"))).first();
    }

    public BedOccupancyPage open() {
        navigateToRoute("bedOccupancy");
        heading.waitFor();
        return this;
    }

    public boolean isLoaded() {
        return heading.isVisible();
    }

    public BedOccupancyPage switchToBedListTab() {
        if (bedListTab.count() > 0) {
            bedListTab.click();
            waitForRouteHash("bed-list");
            new PrimeTableComponent(page).waitForLoaded();
        }
        return this;
    }

    public BedOccupancyPage switchToBedOccupancyTab() {
        if (bedOccupancyTab.count() > 0) {
            bedOccupancyTab.click();
            waitForAngularSettled();
        }
        return this;
    }

    public PrimeTableComponent summaryOrBedTable() {
        return new PrimeTableComponent(page);
    }
}
