package com.medvista.qa.ui.pages.pharmacy;

import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.security.SecretMasker;
import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * Pharmacy Workbench page covering ePrescription Screening/Dispensing
 * and Pharmacy Department Clearance workflows.
 */
public class PharmacyWorkbenchPage extends BasePage {

    public PharmacyWorkbenchPage(Page page) {
        super(page);
    }

    public PharmacyWorkbenchPage openPharmacyModuleFromHome() {
        return Allure.step("Open Pharmacy module from Home", () -> {
            if (!currentUrl().contains("/#/home")) {
                navigateToRoute("home");
            }
            new HomeLauncherPage(page).openModuleTile("Pharmacy");
            return this;
        });
    }

    public PharmacyWorkbenchPage openAllEPrescriptions() {
        return Allure.step("Navigate to Pharmacy -> Screening -> All ePrescriptions", () -> {
            openPharmacyModuleFromHome();
            page.locator("a").filter(new Locator.FilterOptions().setHasText("Screening")).first().click();
            waitForAngularSettled();
            Locator allEpLink = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("All ePrescriptions")).first();
            allEpLink.click(new Locator.ClickOptions().setForce(true));
            waitForAngularSettled();
            unlockPharmacyCounterIfPrompted();
            return this;
        });
    }

    public PharmacyWorkbenchPage openDepartmentClearance() {
        return Allure.step("Navigate to Pharmacy -> Dispense -> Department Clearance", () -> {
            openPharmacyModuleFromHome();
            String url = ConfigManager.getInstance().environment().getBaseUrl() + "/#/Pharmacy/department-clearance";
            page.navigate(url);
            waitForAngularSettled();
            unlockPharmacyCounterIfPrompted();
            return this;
        });
    }

    /**
     * Unlocks the Pharmacy store/counter password modal when prompted.
     * Reads MEDVISTA_PHARMACY_PIN from environment / .env (never hardcoded in source).
     */
    public void unlockPharmacyCounterIfPrompted() {
        Locator passwordInput = page.locator("input[type=\"password\"]").first();
        try {
            passwordInput.waitFor(new Locator.WaitForOptions().setTimeout(4_000));
        } catch (Exception ignored) {
            return;
        }
        if (!passwordInput.isVisible()) {
            return;
        }
        String pin = ConfigManager.getInstance().resolveSetting("MEDVISTA_PHARMACY_PIN", "MEDVISTA_PHARMACY_PIN", null);
        if (pin == null || pin.trim().isEmpty()) {
            throw new IllegalStateException(
                    "Pharmacy counter PIN prompt appeared, but MEDVISTA_PHARMACY_PIN is not configured in .env or environment.");
        }
        SecretMasker.registerSecret(pin);
        Allure.step("Unlock Pharmacy counter with configured PIN", () -> {
            passwordInput.click();
            passwordInput.fill(pin);
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Login")).click();
            waitForAngularSettled();
        });
    }

    /**
     * Completes Screening -> Pick & Pack -> Verification -> Commit Transfer for a patient's ePrescription.
     */
    public void dispenseMedicationForPatient(String patientMatchText, String medicationMatchText) {
        Allure.step("Dispense pharmacy medication for patient: " + patientMatchText, () -> {
            openAllEPrescriptions();
            Locator patientRow = page.getByRole(AriaRole.ROW)
                    .filter(new Locator.FilterOptions().setHasText(patientMatchText))
                    .first();
            if (!patientRow.isVisible()) {
                topBar().searchTopFilter(patientMatchText);
                waitForAngularSettled();
            }
            patientRow.getByRole(AriaRole.BUTTON).first().click();
            waitForAngularSettled();

            if (medicationMatchText != null && !medicationMatchText.isEmpty()) {
                Locator medRow = page.getByRole(AriaRole.ROW)
                        .filter(new Locator.FilterOptions().setHasText(medicationMatchText))
                        .first();
                medRow.locator("p-tablecheckbox div, .p-checkbox-box, div").nth(2).click();
            }

            clickActionButton("Complete Screening");

            // Pick & Pack: select table checkbox before clicking Complete Pick & Pack
            Locator pickCheckbox = page.locator("p-tablecheckbox .p-checkbox-box, p-tablecheckbox div").first();
            try {
                pickCheckbox.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                if (pickCheckbox.isVisible()) {
                    pickCheckbox.click();
                    waitForAngularSettled();
                }
            } catch (Exception ignored) {
                // Checkbox may already be auto-selected
            }
            clickActionButton("Complete Pick & Pack");

            clickActionButton("Complete Verification");
            Locator confirmVerifyBtn = page.locator(".p-dialog, [role='dialog']")
                    .getByRole(AriaRole.BUTTON,
                            new Locator.GetByRoleOptions().setName("Complete Verification").setExact(false))
                    .first();
            try {
                confirmVerifyBtn.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                if (confirmVerifyBtn.isVisible()) {
                    confirmVerifyBtn.click();
                    waitForAngularSettled();
                }
            } catch (Exception ignored) {
                // No confirmation dialog shown
            }

            Locator commitBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Commit Transfer").setExact(false)).first();
            commitBtn.click();
            try {
                commitBtn.waitFor(new Locator.WaitForOptions()
                        .setState(com.microsoft.playwright.options.WaitForSelectorState.HIDDEN)
                        .setTimeout(15_000));
            } catch (Exception ignored) {
                // Fall through
            }
            waitForAngularSettled();
            page.waitForTimeout(1_500);
        });
    }

    /**
     * Completes Pharmacy Department Clearance, cancelling any remaining Out-of-Stock/Screening items first.
     */
    public void completeDepartmentClearanceForPatient(String patientMatchText, String cancelReason) {
        Allure.step("Complete Pharmacy Department Clearance for patient: " + patientMatchText, () -> {
            openDepartmentClearance();
            Locator patientRow = page.getByRole(AriaRole.ROW)
                    .filter(new Locator.FilterOptions().setHasText(patientMatchText))
                    .first();
            if (!patientRow.isVisible()) {
                topBar().searchTopFilter(patientMatchText);
                waitForAngularSettled();
            }
            patientRow.getByRole(AriaRole.BUTTON).first().click();
            waitForAngularSettled();

            Locator oosSection = page.getByLabel("Out of Stock / Screening");
            if (oosSection.isVisible()) {
                Locator itemCheckbox = oosSection.locator(".p-checkbox-box, div").nth(4);
                if (itemCheckbox.isVisible()) {
                    itemCheckbox.click();
                    Locator cancelBtn = page.getByRole(AriaRole.BUTTON,
                            new Page.GetByRoleOptions().setName("Cancel").setExact(true));
                    if (cancelBtn.isVisible()) {
                        cancelBtn.click();
                        Locator reasonInput = page.getByPlaceholder("Why is this being cancelled?");
                        reasonInput.fill(cancelReason != null ? cancelReason : "Cleared for discharge");
                        page.getByRole(AriaRole.BUTTON,
                                new Page.GetByRoleOptions().setName("Cancel items")).click();
                        waitForAngularSettled();
                    }
                }
            }

            clickActionButton("Mark Clearance");
        });
    }

    private void clickActionButton(String label) {
        Locator btn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(label).setExact(false)).first();
        btn.click();
        waitForAngularSettled();
    }
}
