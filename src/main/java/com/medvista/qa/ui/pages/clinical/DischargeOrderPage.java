package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/**
 * Discharge Order queue (#/inpatient/discharge-order) where clinically discharged patients
 * receive "Ready to Bill" release before final ADT billing.
 */
public class DischargeOrderPage extends BasePage {

    private final Locator patientFilterInput;
    private final Locator searchBtn;
    private final Locator clearBtn;
    private final PrimeTableComponent table;

    public DischargeOrderPage(Page page) {
        super(page);
        this.patientFilterInput = page.locator("input[id='Name/MPI'], input[placeholder*='Patient/UHID']").first();
        this.searchBtn = page.locator("button#Search, .layout-content button:has-text('Search')").first();
        this.clearBtn = page.locator("button#Clear, .layout-content button:has-text('Clear')").first();
        this.table = new PrimeTableComponent(page);
    }

    public DischargeOrderPage open() {
        navigateToRoute("dischargeOrder");
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return currentUrl().contains("/inpatient/discharge-order") && table.isVisible();
    }

    public DischargeOrderPage searchByPatient(String patientNameOrUhid) {
        if (table.containsRowWithText(patientNameOrUhid)) {
            return this;
        }
        if (patientFilterInput.count() > 0) {
            patientFilterInput.fill(patientNameOrUhid);
        }
        runAndWaitForApi("/ipd", searchBtn::click);
        table.waitForLoaded();
        return this;
    }

    public boolean hasReadyToBillButtonForRow(String rowText) {
        if (!table.containsRowWithText(rowText)) {
            return false;
        }
        return table.rowContaining(rowText)
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Ready to Bill").setExact(false))
                .count() > 0;
    }

    public void clickReadyToBillForRow(String rowText) {
        table.clickRowActionButton(rowText, "Ready to Bill");
        Locator confirmBtn = page.locator(".p-confirm-dialog:visible button, .p-dialog:visible button")
                .filter(new Locator.FilterOptions().setHasText(java.util.regex.Pattern.compile("Yes|Confirm|Proceed|OK", java.util.regex.Pattern.CASE_INSENSITIVE)));
        try {
            confirmBtn.first().waitFor(new Locator.WaitForOptions()
                    .setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE)
                    .setTimeout(2_500));
            confirmBtn.first().click();
        } catch (Exception ignored) {
            // Some configurations submit Ready to Bill without a secondary confirmation dialog
        }
        waitForAngularSettled();
    }

    public void clearFilters() {
        clearBtn.click();
        table.waitForLoaded();
    }

    public PrimeTableComponent table() {
        return table;
    }
}
