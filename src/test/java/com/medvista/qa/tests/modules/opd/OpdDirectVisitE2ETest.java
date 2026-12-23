package com.medvista.qa.tests.modules.opd;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.op_flow_direct_visit_utkal_dev.OpFlowDirectVisit;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

@Epic("MedVista HIS")
@Feature("OPD Direct Visit Combined Flow E2E")
public class OpdDirectVisitE2ETest extends TestNgBaseTest {

    @Test(groups = {"e2e", "opd", "regression", "direct-visit"},
            description = "Execute OP Flow Direct Visit: Registration -> Direct Visit & Reg Fee -> Combined Lab+Med+Rad Orders -> FDM Billing -> Pharmacy -> Lab -> RIS")
    @Severity(SeverityLevel.BLOCKER)
    public void shouldCompleteOpDirectVisitCombinedFlow() {
        requireMutationsAllowed();
        requireRoles(UserRole.ADMIN);
        OpFlowDirectVisit.main(new String[0]);
    }
}
