package com.medvista.qa.ui.pages.adt;

import com.medvista.qa.ui.base.BasePage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/**
 * ADT Dashboard page (#/adt/dashboard/dashboard).
 */
public class AdtDashboardPage extends BasePage {

    private final Locator admissionSectionHeading;

    public AdtDashboardPage(Page page) {
        super(page);
        this.admissionSectionHeading = page.getByText("IP/ER/DC Admission Information",
                new Page.GetByTextOptions().setExact(false)).first();
    }

    public AdtDashboardPage open() {
        navigateToRoute("adtDashboard");
        admissionSectionHeading.waitFor();
        return this;
    }

    public boolean isLoaded() {
        return admissionSectionHeading.isVisible();
    }

    public boolean hasWardWiseOccupancyChart() {
        return page.getByText("Ward Wise Occupancy", new Page.GetByTextOptions().setExact(false)).first().isVisible();
    }
}
