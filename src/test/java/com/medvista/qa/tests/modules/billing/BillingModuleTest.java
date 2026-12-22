package com.medvista.qa.tests.modules.billing;

import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpBillingApiClient;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.medvista.qa.ui.pages.billing.IpFinalizedBillsPage;
import com.medvista.qa.ui.pages.billing.IpOpenBillsPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("IP Billing")
public class BillingModuleTest extends TestNgBaseTest {

    @Test(groups = {"smoke", "regression", "billing", "api", "readonly"},
            description = "Verify IP Open Bills & Finalized Bills API contracts and UI screens")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldVerifyIpBillingContractsAndScreens() {
        requireRoles(UserRole.ADMIN);
        try (ApiClient api = new ApiClient()) {
            new AuthApiClient(api).login(UserRole.ADMIN);
            IpBillingApiClient billingApi = new IpBillingApiClient(api);
            assertThat(billingApi.getOpenBills(0, 10)).isNotNull();
            assertThat(billingApi.getFinalizedBills(0, 10)).isNotNull();
        }

        Page page = authFlow.switchToRole(UserRole.ADMIN).page();
        assertThat(new IpOpenBillsPage(page).open().isLoaded()).isTrue();
        assertThat(new IpFinalizedBillsPage(page).open().isLoaded()).isTrue();
    }
}
