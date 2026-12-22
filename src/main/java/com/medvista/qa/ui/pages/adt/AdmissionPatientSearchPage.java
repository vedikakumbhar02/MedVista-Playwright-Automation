package com.medvista.qa.ui.pages.adt;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * Pre-admission patient lookup screen (#/adt/admission/admission-patient-search).
 */
public class AdmissionPatientSearchPage extends BasePage {

    private final Locator patientQueryInput;
    private final Locator searchBtn;
    private final Locator clearBtn;
    private final Locator quickRegistrationBtn;
    private final PrimeTableComponent resultsTable;

    public AdmissionPatientSearchPage(Page page) {
        super(page);
        this.patientQueryInput = page.getByPlaceholder("Enter at least 3 characters",
                new Page.GetByPlaceholderOptions().setExact(false));
        this.searchBtn = page.locator("button#searchbutton, .layout-content button:has-text('Search'), .layout-main button:has-text('Search')").first();
        this.clearBtn = page.locator(".layout-content, .layout-main, main")
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Clear").setExact(false)).first();
        this.quickRegistrationBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Quick Registration"));
        this.resultsTable = new PrimeTableComponent(page);
    }

    public AdmissionPatientSearchPage open() {
        navigateToRoute("admissionPatientSearch");
        patientQueryInput.waitFor();
        return this;
    }

    public NewIpAdmissionPage searchAndSelectPatient(String patientNameOrUhid) {
        return Allure.step("Search and select patient for IP Admission: " + patientNameOrUhid, () -> {
            patientQueryInput.fill(patientNameOrUhid);
            runAndWaitForApi("/core/patient/list", searchBtn::click);
            resultsTable.waitForLoaded();
            resultsTable.clickRowActionButton(patientNameOrUhid, "SELECT");
            waitForRouteHash("new-admission");
            return new NewIpAdmissionPage(page);
        });
    }

    public boolean isLoaded() {
        return patientQueryInput.isVisible() && searchBtn.isVisible();
    }

    public void clickQuickRegistration() {
        quickRegistrationBtn.click();
    }

    public void clearSearch() {
        clearBtn.click();
    }
}
