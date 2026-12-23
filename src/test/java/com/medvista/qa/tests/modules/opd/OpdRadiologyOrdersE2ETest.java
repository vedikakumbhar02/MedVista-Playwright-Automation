package com.medvista.qa.tests.modules.opd;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.op_flow_radiology_orders_utkal_dev.OpFlowRadiologyOrders;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

@Epic("MedVista HIS")
@Feature("OPD Radiology Orders E2E")
public class OpdRadiologyOrdersE2ETest extends TestNgBaseTest {

    @Test(groups = {"e2e", "opd", "regression", "radiology"},
            description = "Execute OP Flow with Radiology Orders: Registration -> Appointment -> RIS Order -> FDM Billing -> RIS Conduct -> Reporting & Release")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldCompleteOpRadiologyOrdersFlow() {
        requireMutationsAllowed();
        requireRoles(UserRole.ADMIN);
        OpFlowRadiologyOrders.main(new String[0]);
    }
}
