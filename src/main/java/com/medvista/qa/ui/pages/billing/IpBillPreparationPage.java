package com.medvista.qa.ui.pages.billing;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * IP Bill Preparation workbench (#/adt/ip-billing/open-bills/orders/ip-bill-preparation).
 */
public class IpBillPreparationPage extends BasePage {

    private final Locator processBillBtn;
    private final Locator addPackageBtn;
    private final Locator addDiscountBtn;
    private final PrimeTableComponent itemsTable;

    public IpBillPreparationPage(Page page) {
        super(page);
        this.processBillBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Process Bill").setExact(false));
        this.addPackageBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Add Package").setExact(false));
        this.addDiscountBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Add Discount").setExact(false));
        this.itemsTable = new PrimeTableComponent(page);
    }

    public boolean isLoaded() {
        return currentUrl().contains("ip-bill-preparation") && processBillBtn.isVisible();
    }

    public IpBillPreparationPage openTab(String tabName) {
        Allure.step("Switch Bill Preparation tab to: " + tabName, () -> {
            page.getByText(tabName, new Page.GetByTextOptions().setExact(false)).first().click();
            waitForAngularSettled();
        });
        return this;
    }

    public void clickProcessBill() {
        Allure.step("Click Process Bill", () -> {
            processBillBtn.click();
            waitForAngularSettled();
        });
    }

    public boolean hasAddPackageAction() {
        return addPackageBtn.isVisible();
    }

    public boolean hasAddDiscountAction() {
        return addDiscountBtn.isVisible();
    }

    public IpBillPreparationPage openAdvanceTab() {
        openTab("Advance");
        waitForRouteHash("encounter-advance");
        return this;
    }

    public void openDiscountConfigurationDialog() {
        addDiscountBtn.click();
        dialog().waitForVisible();
    }

    public boolean isFinalizeOrProcessVisible() {
        Locator finalizeBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Finalize Bill").setExact(false));
        return processBillBtn.isVisible() || (finalizeBtn.count() > 0 && finalizeBtn.first().isVisible());
    }

    /**
     * Bills/moves any pending Open Orders (e.g., Pharmacy-dispensed medications) into the IP bill
     * before draft/final invoice generation.
     */
    public IpBillPreparationPage billAllOpenOrdersIfPresent() {
        return Allure.step("Bill any pending Open Orders in IP Bill Preparation", () -> {
            Locator openOrdersTab = page.locator("[role='tab'], .p-tabview-nav a, .p-tabmenu-nav a, a, button, span")
                    .filter(new Locator.FilterOptions().setHasText("Open Orders"))
                    .first();
            try {
                openOrdersTab.waitFor(new Locator.WaitForOptions().setTimeout(6_000));
                if (openOrdersTab.isVisible()) {
                    openOrdersTab.click();
                    waitForAngularSettled();
                }
            } catch (Exception ignored) {
                return this;
            }

            // Select all open order rows via header checkbox or individual row checkboxes
            Locator headerCb = page.locator("p-tableheadercheckbox .p-checkbox-box, thead .p-checkbox-box").first();
            if (headerCb.isVisible()) {
                headerCb.click();
                waitForAngularSettled();
            } else {
                Locator rowCbs = page.locator("tbody p-tablecheckbox .p-checkbox-box, tbody .p-checkbox-box");
                int count = rowCbs.count();
                for (int i = 0; i < count; i++) {
                    if (rowCbs.nth(i).isVisible()) {
                        rowCbs.nth(i).click();
                    }
                }
                waitForAngularSettled();
            }

            // Click the primary billing action button for Open Orders ("Proceed To Billing")
            Locator billActionBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName(java.util.regex.Pattern.compile(
                            "Proceed To Billing|Add to Bill|Move to Bill|Bill Orders|Bill Selected|Process Bill",
                            java.util.regex.Pattern.CASE_INSENSITIVE))).first();
            try {
                billActionBtn.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                if (billActionBtn.isVisible() && billActionBtn.isEnabled()) {
                    billActionBtn.click();
                    waitForAngularSettled();
                    Locator confirmBtn = page.locator(".p-dialog, [role='dialog']")
                            .getByRole(AriaRole.BUTTON,
                                    new Locator.GetByRoleOptions().setName(java.util.regex.Pattern.compile(
                                            "Confirm|Yes|Proceed|Save|Bill",
                                            java.util.regex.Pattern.CASE_INSENSITIVE)))
                            .first();
                    try {
                        confirmBtn.waitFor(new Locator.WaitForOptions().setTimeout(3_000));
                        if (confirmBtn.isVisible()) {
                            confirmBtn.click();
                            waitForAngularSettled();
                        }
                    } catch (Exception ignored) {
                        // No confirmation dialog
                    }
                    page.waitForTimeout(2_000);
                }
            } catch (Exception ignored) {
                // No bill action button available
            }
            return this;
        });
    }

    /**
     * Completes full UI billing from Open Orders -> Finalization Bill -> Draft Invoice.
     */
    public void completeOpenOrdersToDraftInvoiceInUi() {
        Allure.step("Complete Open Orders -> Process Bill -> Finalize Bill -> Create Draft Invoice in UI", () -> {
            // 1. Open Orders -> Proceed To Billing (including confirmation if shown)
            Locator openOrdersTab = page.locator("[role='tab'], .p-tabview-nav a, .p-tabmenu-nav a, a, span")
                    .filter(new Locator.FilterOptions().setHasText("Open Orders"))
                    .first();
            try {
                openOrdersTab.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
                if (openOrdersTab.isVisible()) {
                    openOrdersTab.click();
                    waitForAngularSettled();
                }
            } catch (Exception ignored) {
                // Open Orders tab not present
            }
            Locator proceedBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Proceed To Billing").setExact(false)).first();
            try {
                proceedBtn.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                if (proceedBtn.isVisible() && proceedBtn.isEnabled()) {
                    proceedBtn.click();
                    waitForAngularSettled();
                    Locator confirmProceed = page.locator(".p-dialog, [role='dialog']")
                            .getByRole(AriaRole.BUTTON,
                                    new Locator.GetByRoleOptions().setName("Proceed To Billing").setExact(false))
                            .first();
                    try {
                        confirmProceed.waitFor(new Locator.WaitForOptions().setTimeout(4_000));
                        if (confirmProceed.isVisible()) {
                            confirmProceed.click();
                            waitForAngularSettled();
                        }
                    } catch (Exception ignored) {
                        if (proceedBtn.isVisible() && proceedBtn.isEnabled()) {
                            proceedBtn.click();
                            waitForAngularSettled();
                        }
                    }
                    page.waitForTimeout(1_500);
                }
            } catch (Exception ignored) {
                // No Open Orders to proceed
            }

            // 2. Finalization Bill -> Process Bill -> Finalize Bill -> Yes -> Create a Draft Invoice
            Locator finalizationTab = page.locator("[role='tab'], .p-tabview-nav a, .p-tabmenu-nav a, a, span")
                    .filter(new Locator.FilterOptions().setHasText("Finalization Bill"))
                    .first();
            try {
                finalizationTab.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                if (finalizationTab.isVisible()) {
                    finalizationTab.click();
                    waitForAngularSettled();
                }
            } catch (Exception ignored) {
                // Already on Finalization Bill
            }

            clickButtonIfVisible("Process Bill", 12_000);
            page.waitForTimeout(1_000);
            clickButtonIfVisible("Finalize Bill", 15_000);
            clickButtonIfVisible("Yes", 8_000);

            Locator draftBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Create a Draft Invoice").setExact(false)).first();
            draftBtn.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
            try {
                Page popup = page.waitForPopup(new Page.WaitForPopupOptions().setTimeout(8_000), draftBtn::click);
                if (popup != null && popup != page) {
                    popup.close();
                    page.bringToFront();
                }
            } catch (Exception ignored) {
                // Draft created without popup or popup already closed
            }
            waitForAngularSettled();
            page.waitForTimeout(1_500);
        });
    }

    /**
     * Completes payment & final bill submission from a Draft Invoice screen in UI.
     */
    public void completePaymentAndFinalBillInUi() {
        Allure.step("Complete Re-Finalize -> Pay Now -> Commit & Print -> Submit & Finalize Bill in UI", () -> {
            clickButtonIfVisible("Re-Finalize Bill", 8_000);
            clickButtonIfVisible("Pay Now", 10_000);
            clickButtonIfVisible("Commit & Print", 10_000);
            clickButtonIfVisible("Complete Finalization", 10_000);

            Locator submitFinalizeBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Submit & Finalize Bill").setExact(false)).first();
            submitFinalizeBtn.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
            try {
                Page popup = page.waitForPopup(new Page.WaitForPopupOptions().setTimeout(8_000), submitFinalizeBtn::click);
                if (popup != null && popup != page) {
                    popup.close();
                    page.bringToFront();
                }
            } catch (Exception ignored) {
                // Finalized without popup
            }
            waitForAngularSettled();
            page.waitForTimeout(1_500);
        });
    }

    private void clickButtonIfVisible(String label, double timeoutMs) {
        Locator btn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(label).setExact(false)).first();
        try {
            btn.waitFor(new Locator.WaitForOptions().setTimeout(timeoutMs));
            if (btn.isVisible() && btn.isEnabled()) {
                btn.click();
                waitForAngularSettled();
            }
        } catch (Exception ignored) {
            // Optional button not present in current state
        }
    }

    public PrimeTableComponent itemsTable() {
        return itemsTable;
    }
}
