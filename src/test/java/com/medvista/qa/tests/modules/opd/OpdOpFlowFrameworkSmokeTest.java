package com.medvista.qa.tests.modules.opd;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowNetworkInspector;
import com.medvista.qa.opflow.OpFlowTestDataFactory;
import com.medvista.qa.testng.TestNgBaseTest;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("OPD Framework & Datasets")
public class OpdOpFlowFrameworkSmokeTest extends TestNgBaseTest {

    @Test(groups = {"smoke", "opd", "regression", "readonly"},
            description = "Verify OP Flow datasets load dynamically and FlowContext/NetworkInspector mask secrets and PII")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldLoadOpFlowDatasetsAndMaskSecrets() throws Exception {
        OpFlowDatasets.OpFlowDataset def = OpFlowDatasets.getDataset("default");
        OpFlowDatasets.OpFlowDataset akash = OpFlowDatasets.getDataset("akash");

        assertThat(def.name()).isEqualTo("default");
        assertThat(def.doctor().search()).isEqualTo("Bhuvi");
        assertThat(def.directVisit().specialization()).isEqualTo("Cardiology");
        assertThat(def.directVisit().doctorSearch()).isEqualTo("akash");
        assertThat(def.directVisitExistingPatient().specialization()).isEqualTo("Cardiology");
        assertThat(def.directVisitExistingPatient().existingPatientQueries()).isNotEmpty();
        assertThat(def.directVisitExistingPatient().requireRegistrationFee()).isFalse();
        assertThat(def.serviceOrdersExistingPatient().orderingPhysician()).isEqualTo("Utkal Consultant");
        assertThat(def.serviceOrdersExistingPatient().existingPatientQueries()).isNotEmpty();
        assertThat(akash.name()).isEqualTo("akash");
        assertThat(def.labOrders().testQueries()).isNotEmpty();
        assertThat(def.radiologyOrders().testQueries()).isNotEmpty();
        assertThat(def.serviceOrders().labItemQueries()).isNotEmpty();
        assertThat(def.serviceOrders().radiologyItemQueries()).isNotEmpty();

        OpFlowTestDataFactory.PatientProfile patient = OpFlowDatasets.generateSyntheticPatient();
        assertThat(patient.firstName).isNotBlank();
        assertThat(patient.mobile).hasSize(10);

        OpFlowContext ctx = new OpFlowContext();
        ctx.recordPatient("2026099001", "pid-101");
        ctx.setAuthorizationToken("raw-secret-jwt-token");
        Path statePath = ctx.persistStateSnapshot();
        assertThat(statePath).isNotNull();
        String persisted = new String(Files.readAllBytes(statePath), StandardCharsets.UTF_8);
        assertThat(persisted).doesNotContain("raw-secret-jwt-token");

        String masked = OpFlowNetworkInspector.sanitizeBody(
                "{\"password\":\"sample-secret\",\"access_token\":\"abc\",\"patientName\":\"Test Patient\"}");
        assertThat(masked).doesNotContain("sample-secret").doesNotContain("Test Patient");

        ctx.sampleNumber = "SN9999";
        ctx.radiologyReportReleased = true;
        com.medvista.qa.opflow.OpFlowMasterDataResolver.assertFlowIntegrity(ctx, new OpFlowNetworkInspector(ctx), true, true);
    }
}
