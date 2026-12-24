package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * Inpatient Physician Dashboard page for Doctor role workflows.
 */
public class PhysicianDashboardPage extends BasePage {

    private final PrimeTableComponent patientTable;

    public PhysicianDashboardPage(Page page) {
        super(page);
        this.patientTable = new PrimeTableComponent(page);
    }

    /**
     * Navigates from Home -> In Patient -> Physician Dashboard.
     */
    public PhysicianDashboardPage openFromHome() {
        return Allure.step("Open Physician Dashboard from Home", () -> {
            if (!currentUrl().contains("/#/home")) {
                navigateToRoute("home");
            }
            new HomeLauncherPage(page).openModuleTile("In Patient");

            Locator physicianLink = page.getByRole(AriaRole.LINK,
                    new Page.GetByRoleOptions().setName("Physician Dashboard"));
            if (!physicianLink.isVisible()) {
                Locator sidebarTop = page.locator(".layout-sidebar-top").first();
                if (sidebarTop.isVisible()) {
                    sidebarTop.click();
                }
            }
            if (physicianLink.isVisible()) {
                physicianLink.click();
                waitForAngularSettled();
            }

            Locator sidebarCollapseBtn = page.locator("app-sidebar").getByRole(AriaRole.BUTTON).first();
            if (sidebarCollapseBtn.isVisible()) {
                sidebarCollapseBtn.click();
            }
            page.mouse().move(900, 360);
            waitForAngularSettled();
            patientTable.waitForLoaded();
            return this;
        });
    }

    public PhysicianDashboardPage filterByPatient(String query) {
        if (patientTable.containsRowWithText(query)) {
            return this;
        }
        topBar().searchTopFilter(query);
        patientTable.waitForLoaded();
        return this;
    }

    public ClinicalCaseSheetPage openPatientCaseSheet(String patientMatchText) {
        return Allure.step("Open Clinical Case Sheet from Physician Dashboard for: " + patientMatchText, () -> {
            filterByPatient(patientMatchText);
            Locator row = page.getByRole(AriaRole.ROW)
                    .filter(new Locator.FilterOptions().setHasText(patientMatchText))
                    .first();
            row.getByRole(AriaRole.BUTTON).first().click();
            ClinicalCaseSheetPage caseSheet = new ClinicalCaseSheetPage(page);
            caseSheet.waitUntilLoaded();
            return caseSheet;
        });
    }
}
