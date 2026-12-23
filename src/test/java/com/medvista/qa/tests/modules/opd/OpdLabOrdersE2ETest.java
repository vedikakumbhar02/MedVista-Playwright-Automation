package com.medvista.qa.tests.modules.opd;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.op_flow_lab_orders_utkal_dev.OpFlowLabOrders;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

@Epic("MedVista HIS")
@Feature("OPD Lab Orders E2E")
public class OpdLabOrdersE2ETest extends TestNgBaseTest {

    @Test(groups = {"e2e", "opd", "regression", "lab"},
            description = "Execute OP Flow with Lab Orders: Registration -> Appointment -> Lab Order -> FDM Billing -> Sample Collection -> Resulting & Release")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldCompleteOpLabOrdersFlow() {
        requireMutationsAllowed();
        requireRoles(UserRole.ADMIN);
        OpFlowLabOrders.main(new String[0]);
    }
}
