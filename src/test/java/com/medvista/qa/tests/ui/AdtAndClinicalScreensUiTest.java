package com.medvista.qa.tests.ui;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.extensions.BaseTest;
import com.medvista.qa.extensions.RequiresRoles;
import com.medvista.qa.ui.pages.adt.AdtDashboardPage;
import com.medvista.qa.ui.pages.adt.AllAdmissionsPage;
import com.medvista.qa.ui.pages.adt.BedOccupancyPage;
import com.medvista.qa.ui.pages.adt.DischargeRequestPage;
import com.medvista.qa.ui.pages.billing.IpFinalizedBillsPage;
import com.medvista.qa.ui.pages.billing.IpOpenBillsPage;
import com.medvista.qa.ui.pages.clinical.AdmitNursingAssessmentPage;
import com.medvista.qa.ui.pages.clinical.DischargeOrderPage;
import com.medvista.qa.ui.pages.clinical.DischargeSignOffPage;
import com.medvista.qa.ui.pages.clinical.DischargeTrackerPage;
import com.medvista.qa.ui.pages.clinical.DischargedPatientPage;
import com.medvista.qa.ui.pages.clinical.NursingDashboardPage;
import com.medvista.qa.ui.pages.clinical.PendingAcknowledgementPage;
import com.medvista.qa.ui.pages.fdm.ExpressRegistrationPage;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("IP Admission to Discharge UI Navigation")
@Tag("ui")
@Tag("readonly")
@RequiresRoles({UserRole.ADMIN})
class AdtAndClinicalScreensUiTest extends BaseTest {

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("Read-only UI walkthrough across Registration, ADT, Nursing, Discharge Tracker/Orders, and IP Billing screens")
    @Description("Verifies every stage screen from IP Admission to Final Discharge renders its Angular + PrimeNG components cleanly.")
    void shouldNavigateAllIpLifecycleScreensReadOnly() {
        var page = authFlow.switchToRole(UserRole.ADMIN).page();

        ExpressRegistrationPage expressReg = new ExpressRegistrationPage(page).open();
        assertThat(expressReg.isLoaded()).isTrue();

        AdtDashboardPage adtDashboard = new AdtDashboardPage(page).open();
        assertThat(adtDashboard.isLoaded()).isTrue();
        assertThat(adtDashboard.hasWardWiseOccupancyChart()).isTrue();

        BedOccupancyPage bedView = new BedOccupancyPage(page).open();
        assertThat(bedView.isLoaded()).isTrue();
        bedView.switchToBedListTab();
        assertThat(bedView.summaryOrBedTable().rowCount()).isGreaterThanOrEqualTo(0);

        AllAdmissionsPage allAdmissions = new AllAdmissionsPage(page).open();
        assertThat(allAdmissions.isLoaded()).isTrue();
        assertThat(allAdmissions.table().headers()).isNotEmpty();

        NursingDashboardPage nursingDashboard = new NursingDashboardPage(page).open();
        assertThat(nursingDashboard.isLoaded()).isTrue();

        PendingAcknowledgementPage ackPending = new PendingAcknowledgementPage(page).open();
        assertThat(ackPending.isLoaded()).isTrue();

        AdmitNursingAssessmentPage admitNursing = new AdmitNursingAssessmentPage(page).open();
        assertThat(admitNursing.isLoaded()).isTrue();

        DischargeTrackerPage tracker = new DischargeTrackerPage(page).open();
        assertThat(tracker.isLoaded()).isTrue();
        tracker.openClinicalDischargeTab();
        tracker.openDepartmentClearanceTab();
        tracker.openFinalDischargeTab();

        DischargeSignOffPage signOff = new DischargeSignOffPage(page).open();
        assertThat(signOff.isLoaded()).isTrue();

        DischargeOrderPage dischargeOrder = new DischargeOrderPage(page).open();
        assertThat(dischargeOrder.isLoaded()).isTrue();

        DischargeRequestPage dischargeRequest = new DischargeRequestPage(page).open();
        assertThat(dischargeRequest.isLoaded()).isTrue();

        DischargedPatientPage dischargedPatients = new DischargedPatientPage(page).openDischargedPatients();
        assertThat(dischargedPatients.table().isVisible()).isTrue();

        IpOpenBillsPage openBills = new IpOpenBillsPage(page).open();
        assertThat(openBills.isLoaded()).isTrue();

        IpFinalizedBillsPage finalizedBills = new IpFinalizedBillsPage(page).open();
        assertThat(finalizedBills.isLoaded()).isTrue();
    }
}
