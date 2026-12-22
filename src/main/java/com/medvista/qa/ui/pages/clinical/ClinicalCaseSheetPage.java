package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * Clinical Station Case Sheet Workbench (#/inpatient/clinical-station/clinical-station-casesheet/patient-detail).
 */
public class ClinicalCaseSheetPage extends BasePage {

    private final Locator orderBasketBtn;
    private final Locator otherActionsBtn;

    public ClinicalCaseSheetPage(Page page) {
        super(page);
        this.orderBasketBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Order Basket").setExact(false));
        this.otherActionsBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Other Actions").setExact(false));
    }

    public boolean isLoaded() {
        return (currentUrl().contains("casesheet") || currentUrl().contains("patient-detail")
                || currentUrl().contains("clinical-station")) && orderBasketBtn.isVisible();
    }

    public ClinicalCaseSheetPage waitUntilLoaded() {
        orderBasketBtn.waitFor(new Locator.WaitForOptions()
                .setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE));
        waitForAngularSettled();
        sidebar().ensureCollapsedAndMovePointerClear();
        return this;
    }

    public ClinicalCaseSheetPage openOrderBasket() {
        Allure.step("Open Clinical Order Basket modal", () -> {
            orderBasketBtn.click();
            dialog().waitForVisible();
        });
        return this;
    }

    public ClinicalCaseSheetPage openClinicalTab(String tabName) {
        Allure.step("Switch Case Sheet tab to: " + tabName, () -> {
            page.getByText(tabName, new Page.GetByTextOptions().setExact(false)).first().click();
            waitForAngularSettled();
        });
        return this;
    }

    public ClinicalCaseSheetPage openOtherAction(String actionLabel) {
        Allure.step("Trigger Other Action: " + actionLabel, () -> {
            otherActionsBtn.click();
            page.locator(".p-menu, .p-tieredmenu, [role='menu']")
                    .getByText(actionLabel, new Locator.GetByTextOptions().setExact(false))
                    .first()
                    .click();
            waitForAngularSettled();
        });
        return this;
    }

    public ClinicalCaseSheetPage openInitiateDischargeDialog() {
        openOtherAction("Initiate Discharge");
        dialog().waitForVisible();
        return this;
    }

    public ClinicalCaseSheetPage submitInitiateClinicalDischarge(String dischargeType, String dischargeReason) {
        return Allure.step("Submit Initiate Clinical Discharge dialog", () -> {
            openInitiateDischargeDialog();
            Locator modal = dialog().root();
            if (dischargeType != null && !dischargeType.isEmpty()) {
                dropdown().selectByLabel("Discharge Type", dischargeType);
            }
            if (dischargeReason != null && !dischargeReason.isEmpty()) {
                dropdown().selectByLabel("Reason For Discharge", dischargeReason);
            }
            modal.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName("Initiate Clinical Discharge").setExact(false))
                    .first().click();
            waitForAngularSettled();
            return this;
        });
    }

    public ClinicalCaseSheetPage openOfflineOrdersTab(String orderCategory) {
        openClinicalTab("Offline Orders");
        if (orderCategory != null && !orderCategory.isEmpty()) {
            page.locator("[role='tab'], a, button, span")
                    .filter(new Locator.FilterOptions().setHasText(orderCategory))
                    .first().click();
            waitForAngularSettled();
        }
        return this;
    }
}
