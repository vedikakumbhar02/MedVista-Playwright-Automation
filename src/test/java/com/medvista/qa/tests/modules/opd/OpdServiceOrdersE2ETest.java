package com.medvista.qa.tests.modules.opd;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.op_flow_service_orders_utkal_dev.OpFlowServiceOrders;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

@Epic("MedVista HIS")
@Feature("OPD New Service Orders E2E")
public class OpdServiceOrdersE2ETest extends TestNgBaseTest {

    @Test(groups = {"e2e", "opd", "regression", "service-orders"},
            description = "Execute OP Flow with New Service Orders: FDM Service Orders (Lab + Radiology) & Billing -> Lab Collection/Release -> RIS Conduct/Release")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldCompleteOpServiceOrdersFlow() {
        requireMutationsAllowed();
        requireRoles(UserRole.ADMIN);
        OpFlowServiceOrders.main(new String[0]);
    }
}
