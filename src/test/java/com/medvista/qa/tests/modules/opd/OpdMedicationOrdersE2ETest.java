package com.medvista.qa.tests.modules.opd;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.op_flow_medication_orders_utkal_dev.OpFLow;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

@Epic("MedVista HIS")
@Feature("OPD Medication Orders E2E")
public class OpdMedicationOrdersE2ETest extends TestNgBaseTest {

    @Test(groups = {"e2e", "opd", "regression", "medication"},
            description = "Execute OP Flow with Medication Orders: Registration -> Appointment -> Consultation Med Order -> OP Pharmacy -> FDM Final Billing")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldCompleteOpMedicationOrdersFlow() {
        requireMutationsAllowed();
        requireRoles(UserRole.ADMIN);
        OpFLow.main(new String[0]);
    }
}
