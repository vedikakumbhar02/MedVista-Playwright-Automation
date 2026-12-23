package com.medvista.qa.opflow;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared dynamic transaction state passed across OP Flow modules.
 * Runtime authorization and refresh tokens are kept transient and never written to disk.
 */
public class OpFlowContext {

    private static final Logger LOG = LogManager.getLogger(OpFlowContext.class);
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .setSerializationInclusion(JsonInclude.Include.NON_NULL)
            .enable(SerializationFeature.INDENT_OUTPUT);

    public String datasetName;

    public String patientId;
    public String patientFirstName;
    public String patientFullName;
    public String mriNumber;
    public String mpi;
    public String appointmentId;
    public String appointmentDetails;
    public String encounterId;
    public String slotId;
    public String practitionerId;
    public String facilityId;
    public String facilityUnitId;

    @JsonIgnore
    private transient String authorizationToken;
    @JsonIgnore
    private transient String refreshToken;
    public boolean authorizationTokenCaptured;
    public boolean refreshTokenCaptured;

    public String medicationId;
    public String prescriptionId;
    public String medicationOrderId;
    public String selectedMedication;
    public String labOrderName;
    public String radiologyOrderName;
    public String pharmacyId;
    public String counterId;
    public String shiftId;
    public String shiftNumber;
    public String itemId;
    public String batchId;
    public String uomId;
    public String billId;
    public String invoiceId;
    public String paymentId;
    public String receiptNumber;
    public String fdmBillingId;
    public String currentDateTime;
    public String availableQuantity;
    public String actualPrice;
    public String tax;
    public String totalPayableAmount;
    public String sampleNumber;
    public String labResultId;
    public String radiologyConductId;
    public String radiologyReportId;

    public boolean doctorCoverageConfigured = true;
    public final List<String> redMedications = new ArrayList<String>();
    public final List<String> applicationDefects = new ArrayList<String>();

    public boolean patientRegistered;
    public boolean appointmentBooked;
    public boolean consultationPaid;
    public boolean patientArrived;
    public boolean medicationOrdered;
    public boolean labOrdered;
    public boolean pharmacyBilled;
    public boolean fdmBilled;
    public boolean sampleCollected;
    public boolean sampleDispatched;
    public boolean sampleReceived;
    public boolean labResultEntered;
    public boolean labResultReleased;
    public boolean radiologyOrdered;
    public boolean radiologyCheckedIn;
    public boolean radiologyConducted;
    public boolean radiologyReported;
    public boolean radiologyReportReleased;

    public synchronized void setAuthorizationToken(String token) {
        if (token != null && !token.trim().isEmpty()) {
            this.authorizationToken = token;
            this.authorizationTokenCaptured = true;
        }
    }

    @JsonIgnore
    public String getAuthorizationToken() {
        return authorizationToken;
    }

    public synchronized void setRefreshToken(String token) {
        if (token != null && !token.trim().isEmpty()) {
            this.refreshToken = token;
            this.refreshTokenCaptured = true;
        }
    }

    @JsonIgnore
    public String getRefreshToken() {
        return refreshToken;
    }

    public synchronized void recordPatient(String mri, String patId) {
        if (mri != null && !mri.trim().isEmpty()) {
            this.mriNumber = mri;
            this.mpi = mri;
            this.patientRegistered = true;
        }
        if (patId != null && !patId.trim().isEmpty()) {
            this.patientId = patId;
        }
    }

    public synchronized void recordAppointment(String apptId, String slId, String encId, String pracId, String details) {
        if (apptId != null && !apptId.trim().isEmpty()) {
            this.appointmentId = apptId;
            this.appointmentBooked = true;
        }
        if (slId != null && !slId.trim().isEmpty()) {
            this.slotId = slId;
        }
        if (encId != null && !encId.trim().isEmpty()) {
            this.encounterId = encId;
        }
        if (pracId != null && !pracId.trim().isEmpty()) {
            this.practitionerId = pracId;
        }
        if (details != null && !details.trim().isEmpty()) {
            this.appointmentDetails = details;
        }
    }

    public synchronized Path persistStateSnapshot() {
        this.currentDateTime = LocalDateTime.now().toString();
        String dirCfg = OpFlowConfig.get("reports.dir");
        Path stateDir = Paths.get(dirCfg.isEmpty() ? "target/opflow-reports" : dirCfg, "state");
        try {
            Files.createDirectories(stateDir);
            Path stateFile = stateDir.resolve("latest-flow-state.json");
            String json = MAPPER.writeValueAsString(this);
            Files.write(stateFile, json.getBytes(StandardCharsets.UTF_8));
            return stateFile.toAbsolutePath();
        } catch (IOException e) {
            LOG.warn("Failed to persist OP FlowContext state: {}", e.getMessage());
            return null;
        }
    }
}
