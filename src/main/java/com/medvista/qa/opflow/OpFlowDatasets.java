package com.medvista.qa.opflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Jackson-backed Java 11 loader for external OP Flow JSON dataset definitions
 * (testdata/op-flow-datasets.json), preserving dynamic dataset switching via -Ddataset / -Dtestdata.file.
 */
public final class OpFlowDatasets {

    private static final String DEFAULT_RESOURCE = "testdata/op-flow-datasets.json";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static final class ExecutionConfig {
        private final int executions;
        private final String browser;
        private final boolean headless;
        private final int timeoutMs;
        private final int navigationTimeoutMs;
        private final String executionMode;
        private final String timezone;

        public ExecutionConfig(int executions, String browser, boolean headless, int timeoutMs,
                               int navigationTimeoutMs, String executionMode, String timezone) {
            this.executions = executions;
            this.browser = browser;
            this.headless = headless;
            this.timeoutMs = timeoutMs;
            this.navigationTimeoutMs = navigationTimeoutMs;
            this.executionMode = executionMode;
            this.timezone = timezone;
        }

        public int executions() { return executions; }
        public String browser() { return browser; }
        public boolean headless() { return headless; }
        public int timeoutMs() { return timeoutMs; }
        public int navigationTimeoutMs() { return navigationTimeoutMs; }
        public String executionMode() { return executionMode; }
        public String timezone() { return timezone; }
    }

    public static final class DoctorDataset {
        private final String search;
        private final String fullName;
        private final String specialty;
        private final int index;
        private final String usernameKey;
        private final String passwordKey;

        public DoctorDataset(String search, String fullName, String specialty, int index, String usernameKey, String passwordKey) {
            this.search = search;
            this.fullName = fullName;
            this.specialty = specialty;
            this.index = index;
            this.usernameKey = usernameKey;
            this.passwordKey = passwordKey;
        }

        public String search() { return search; }
        public String fullName() { return fullName; }
        public String specialty() { return specialty; }
        public int index() { return index; }
        public String usernameKey() { return usernameKey; }
        public String passwordKey() { return passwordKey; }
        public boolean hasCredentialsKeys() {
            return usernameKey != null && !usernameKey.trim().isEmpty()
                    && passwordKey != null && !passwordKey.trim().isEmpty();
        }
    }

    public static final class AppointmentDataset {
        private final String paymentMode;
        public AppointmentDataset(String paymentMode) { this.paymentMode = paymentMode; }
        public String paymentMode() { return paymentMode; }
    }

    public static final class ConsultationDataset {
        private final String preferredMedication;
        private final String dosage;
        private final String frequency;
        private final String priority;
        private final String duration;
        private final List<String> medSearchFallbacks;

        public ConsultationDataset(String preferredMedication, String dosage, String frequency,
                                   String priority, String duration, List<String> medSearchFallbacks) {
            this.preferredMedication = preferredMedication;
            this.dosage = dosage;
            this.frequency = frequency;
            this.priority = priority;
            this.duration = duration;
            this.medSearchFallbacks = medSearchFallbacks;
        }

        public String preferredMedication() { return preferredMedication; }
        public String dosage() { return dosage; }
        public String frequency() { return frequency; }
        public String priority() { return priority; }
        public String duration() { return duration; }
        public List<String> medSearchFallbacks() { return medSearchFallbacks; }
    }

    public static final class PharmacyDataset {
        private final String counter;
        private final String openingBalance;
        public PharmacyDataset(String counter, String openingBalance) {
            this.counter = counter;
            this.openingBalance = openingBalance;
        }
        public String counter() { return counter; }
        public String openingBalance() { return openingBalance; }
    }

    public static final class FdmBillingDataset {
        private final String preferredBillItem;
        private final List<String> billItemQueries;
        public FdmBillingDataset(String preferredBillItem, List<String> billItemQueries) {
            this.preferredBillItem = preferredBillItem;
            this.billItemQueries = billItemQueries;
        }
        public String preferredBillItem() { return preferredBillItem; }
        public List<String> billItemQueries() { return billItemQueries; }
    }

    public static final class LabOrdersDataset {
        private final String preferredTest;
        private final List<String> testQueries;
        private final List<String> excludedTestCodes;
        private final List<String> excludedKeywords;
        private final String priority;
        private final String collectionRemark;
        private final String receiveComment;
        private final String defaultNumericResult;
        private final String defaultTextResult;

        public LabOrdersDataset(String preferredTest, List<String> testQueries, List<String> excludedTestCodes,
                                List<String> excludedKeywords, String priority, String collectionRemark,
                                String receiveComment, String defaultNumericResult, String defaultTextResult) {
            this.preferredTest = preferredTest;
            this.testQueries = testQueries;
            this.excludedTestCodes = excludedTestCodes;
            this.excludedKeywords = excludedKeywords;
            this.priority = priority;
            this.collectionRemark = collectionRemark;
            this.receiveComment = receiveComment;
            this.defaultNumericResult = defaultNumericResult;
            this.defaultTextResult = defaultTextResult;
        }

        public String preferredTest() { return preferredTest; }
        public List<String> testQueries() { return testQueries; }
        public List<String> excludedTestCodes() { return excludedTestCodes; }
        public List<String> excludedKeywords() { return excludedKeywords; }
        public String priority() { return priority; }
        public String collectionRemark() { return collectionRemark; }
        public String receiveComment() { return receiveComment; }
        public String defaultNumericResult() { return defaultNumericResult; }
        public String defaultTextResult() { return defaultTextResult; }
    }

    public static final class RadiologyOrdersDataset {
        private final String preferredTest;
        private final List<String> testQueries;
        private final List<String> excludedTestCodes;
        private final List<String> excludedKeywords;
        private final String priority;
        private final String conductRemark;
        private final String reportNotes;
        private final String resultType;

        public RadiologyOrdersDataset(String preferredTest, List<String> testQueries, List<String> excludedTestCodes,
                                      List<String> excludedKeywords, String priority, String conductRemark,
                                      String reportNotes, String resultType) {
            this.preferredTest = preferredTest;
            this.testQueries = testQueries;
            this.excludedTestCodes = excludedTestCodes;
            this.excludedKeywords = excludedKeywords;
            this.priority = priority;
            this.conductRemark = conductRemark;
            this.reportNotes = reportNotes;
            this.resultType = resultType;
        }

        public String preferredTest() { return preferredTest; }
        public List<String> testQueries() { return testQueries; }
        public List<String> excludedTestCodes() { return excludedTestCodes; }
        public List<String> excludedKeywords() { return excludedKeywords; }
        public String priority() { return priority; }
        public String conductRemark() { return conductRemark; }
        public String reportNotes() { return reportNotes; }
        public String resultType() { return resultType; }
    }

    public static final class ServiceOrdersDataset {
        private final String orderingPhysician;
        private final String usernameKey;
        private final String passwordKey;
        private final String labCategory;
        private final String preferredLabItem;
        private final List<String> labItemQueries;
        private final String radiologyCategory;
        private final String preferredRadiologyItem;
        private final List<String> radiologyItemQueries;
        private final List<String> excludedItemCodes;
        private final List<String> excludedKeywords;
        private final String paymentMode;

        public ServiceOrdersDataset(String orderingPhysician, String usernameKey, String passwordKey,
                                    String labCategory, String preferredLabItem, List<String> labItemQueries,
                                    String radiologyCategory, String preferredRadiologyItem,
                                    List<String> radiologyItemQueries, List<String> excludedItemCodes,
                                    List<String> excludedKeywords, String paymentMode) {
            this.orderingPhysician = orderingPhysician;
            this.usernameKey = usernameKey;
            this.passwordKey = passwordKey;
            this.labCategory = labCategory;
            this.preferredLabItem = preferredLabItem;
            this.labItemQueries = labItemQueries;
            this.radiologyCategory = radiologyCategory;
            this.preferredRadiologyItem = preferredRadiologyItem;
            this.radiologyItemQueries = radiologyItemQueries;
            this.excludedItemCodes = excludedItemCodes;
            this.excludedKeywords = excludedKeywords;
            this.paymentMode = paymentMode;
        }

        public String orderingPhysician() { return orderingPhysician; }
        public String usernameKey() { return usernameKey; }
        public String passwordKey() { return passwordKey; }
        public String labCategory() { return labCategory; }
        public String preferredLabItem() { return preferredLabItem; }
        public List<String> labItemQueries() { return labItemQueries; }
        public String radiologyCategory() { return radiologyCategory; }
        public String preferredRadiologyItem() { return preferredRadiologyItem; }
        public List<String> radiologyItemQueries() { return radiologyItemQueries; }
        public List<String> excludedItemCodes() { return excludedItemCodes; }
        public List<String> excludedKeywords() { return excludedKeywords; }
        public String paymentMode() { return paymentMode; }
    }

    public static final class DirectVisitDataset {
        private final String specialization;
        private final String doctorSearch;
        private final String doctorFullName;
        private final String usernameKey;
        private final String passwordKey;
        private final String payerType;
        private final String conductMode;
        private final String visitType;
        private final int maxRegistrationFeeAttempts;

        public DirectVisitDataset(String specialization, String doctorSearch, String doctorFullName,
                                  String usernameKey, String passwordKey, String payerType,
                                  String conductMode, String visitType, int maxRegistrationFeeAttempts) {
            this.specialization = specialization;
            this.doctorSearch = doctorSearch;
            this.doctorFullName = doctorFullName;
            this.usernameKey = usernameKey;
            this.passwordKey = passwordKey;
            this.payerType = payerType;
            this.conductMode = conductMode;
            this.visitType = visitType;
            this.maxRegistrationFeeAttempts = maxRegistrationFeeAttempts;
        }

        public String specialization() { return specialization; }
        public String doctorSearch() { return doctorSearch; }
        public String doctorFullName() { return doctorFullName; }
        public String usernameKey() { return usernameKey; }
        public String passwordKey() { return passwordKey; }
        public String payerType() { return payerType; }
        public String conductMode() { return conductMode; }
        public String visitType() { return visitType; }
        public int maxRegistrationFeeAttempts() { return maxRegistrationFeeAttempts; }
    }

    public static final class DirectVisitExistingPatientDataset {
        private final String existingPatientUhid;
        private final List<String> existingPatientQueries;
        private final String specialization;
        private final String doctorSearch;
        private final String doctorFullName;
        private final String usernameKey;
        private final String passwordKey;
        private final String payerType;
        private final String conductMode;
        private final String visitType;
        private final boolean requireRegistrationFee;
        private final int maxRegistrationFeeAttempts;

        public DirectVisitExistingPatientDataset(
                String existingPatientUhid, List<String> existingPatientQueries,
                String specialization, String doctorSearch, String doctorFullName,
                String usernameKey, String passwordKey, String payerType,
                String conductMode, String visitType, boolean requireRegistrationFee,
                int maxRegistrationFeeAttempts) {
            this.existingPatientUhid = existingPatientUhid;
            this.existingPatientQueries = existingPatientQueries;
            this.specialization = specialization;
            this.doctorSearch = doctorSearch;
            this.doctorFullName = doctorFullName;
            this.usernameKey = usernameKey;
            this.passwordKey = passwordKey;
            this.payerType = payerType;
            this.conductMode = conductMode;
            this.visitType = visitType;
            this.requireRegistrationFee = requireRegistrationFee;
            this.maxRegistrationFeeAttempts = maxRegistrationFeeAttempts;
        }

        public String existingPatientUhid() { return existingPatientUhid; }
        public List<String> existingPatientQueries() { return existingPatientQueries; }
        public String specialization() { return specialization; }
        public String doctorSearch() { return doctorSearch; }
        public String doctorFullName() { return doctorFullName; }
        public String usernameKey() { return usernameKey; }
        public String passwordKey() { return passwordKey; }
        public String payerType() { return payerType; }
        public String conductMode() { return conductMode; }
        public String visitType() { return visitType; }
        public boolean requireRegistrationFee() { return requireRegistrationFee; }
        public int maxRegistrationFeeAttempts() { return maxRegistrationFeeAttempts; }
    }

    public static final class ServiceOrdersExistingPatientDataset {
        private final String existingPatientUhid;
        private final List<String> existingPatientQueries;
        private final String orderingPhysician;
        private final String usernameKey;
        private final String passwordKey;
        private final String labCategory;
        private final String preferredLabItem;
        private final List<String> labItemQueries;
        private final String radiologyCategory;
        private final String preferredRadiologyItem;
        private final List<String> radiologyItemQueries;
        private final List<String> excludedItemCodes;
        private final List<String> excludedKeywords;
        private final String paymentMode;

        public ServiceOrdersExistingPatientDataset(
                String existingPatientUhid, List<String> existingPatientQueries,
                String orderingPhysician, String usernameKey, String passwordKey,
                String labCategory, String preferredLabItem, List<String> labItemQueries,
                String radiologyCategory, String preferredRadiologyItem, List<String> radiologyItemQueries,
                List<String> excludedItemCodes, List<String> excludedKeywords, String paymentMode) {
            this.existingPatientUhid = existingPatientUhid;
            this.existingPatientQueries = existingPatientQueries;
            this.orderingPhysician = orderingPhysician;
            this.usernameKey = usernameKey;
            this.passwordKey = passwordKey;
            this.labCategory = labCategory;
            this.preferredLabItem = preferredLabItem;
            this.labItemQueries = labItemQueries;
            this.radiologyCategory = radiologyCategory;
            this.preferredRadiologyItem = preferredRadiologyItem;
            this.radiologyItemQueries = radiologyItemQueries;
            this.excludedItemCodes = excludedItemCodes;
            this.excludedKeywords = excludedKeywords;
            this.paymentMode = paymentMode;
        }

        public String existingPatientUhid() { return existingPatientUhid; }
        public List<String> existingPatientQueries() { return existingPatientQueries; }
        public String orderingPhysician() { return orderingPhysician; }
        public String usernameKey() { return usernameKey; }
        public String passwordKey() { return passwordKey; }
        public String labCategory() { return labCategory; }
        public String preferredLabItem() { return preferredLabItem; }
        public List<String> labItemQueries() { return labItemQueries; }
        public String radiologyCategory() { return radiologyCategory; }
        public String preferredRadiologyItem() { return preferredRadiologyItem; }
        public List<String> radiologyItemQueries() { return radiologyItemQueries; }
        public List<String> excludedItemCodes() { return excludedItemCodes; }
        public List<String> excludedKeywords() { return excludedKeywords; }
        public String paymentMode() { return paymentMode; }

        public ServiceOrdersDataset toServiceOrdersDataset() {
            return new ServiceOrdersDataset(
                    orderingPhysician, usernameKey, passwordKey, labCategory, preferredLabItem,
                    labItemQueries, radiologyCategory, preferredRadiologyItem, radiologyItemQueries,
                    excludedItemCodes, excludedKeywords, paymentMode);
        }
    }

    public static final class OpFlowDataset {
        private final String name;
        private final String description;
        private final DoctorDataset doctor;
        private final AppointmentDataset appointment;
        private final ConsultationDataset consultation;
        private final PharmacyDataset pharmacy;
        private final FdmBillingDataset fdmBilling;
        private final LabOrdersDataset labOrders;
        private final RadiologyOrdersDataset radiologyOrders;
        private final ServiceOrdersDataset serviceOrders;
        private final DirectVisitDataset directVisit;
        private final DirectVisitExistingPatientDataset directVisitExistingPatient;
        private final ServiceOrdersExistingPatientDataset serviceOrdersExistingPatient;

        public OpFlowDataset(String name, String description, DoctorDataset doctor,
                             AppointmentDataset appointment, ConsultationDataset consultation,
                             PharmacyDataset pharmacy, FdmBillingDataset fdmBilling,
                             LabOrdersDataset labOrders, RadiologyOrdersDataset radiologyOrders,
                             ServiceOrdersDataset serviceOrders, DirectVisitDataset directVisit,
                             DirectVisitExistingPatientDataset directVisitExistingPatient,
                             ServiceOrdersExistingPatientDataset serviceOrdersExistingPatient) {
            this.name = name;
            this.description = description;
            this.doctor = doctor;
            this.appointment = appointment;
            this.consultation = consultation;
            this.pharmacy = pharmacy;
            this.fdmBilling = fdmBilling;
            this.labOrders = labOrders;
            this.radiologyOrders = radiologyOrders;
            this.serviceOrders = serviceOrders;
            this.directVisit = directVisit;
            this.directVisitExistingPatient = directVisitExistingPatient;
            this.serviceOrdersExistingPatient = serviceOrdersExistingPatient;
        }

        public String name() { return name; }
        public String description() { return description; }
        public DoctorDataset doctor() { return doctor; }
        public AppointmentDataset appointment() { return appointment; }
        public ConsultationDataset consultation() { return consultation; }
        public PharmacyDataset pharmacy() { return pharmacy; }
        public FdmBillingDataset fdmBilling() { return fdmBilling; }
        public LabOrdersDataset labOrders() { return labOrders; }
        public RadiologyOrdersDataset radiologyOrders() { return radiologyOrders; }
        public ServiceOrdersDataset serviceOrders() { return serviceOrders; }
        public DirectVisitDataset directVisit() { return directVisit; }
        public DirectVisitExistingPatientDataset directVisitExistingPatient() { return directVisitExistingPatient; }
        public ServiceOrdersExistingPatientDataset serviceOrdersExistingPatient() { return serviceOrdersExistingPatient; }
    }

    private OpFlowDatasets() {
    }

    public static synchronized JsonNode loadRoot() {
        String customPath = OpFlowConfig.get("testdata.file");
        try {
            if (!customPath.isEmpty()) {
                Path path = Paths.get(customPath);
                if (!Files.exists(path)) {
                    throw new IllegalStateException("Configured testdata.file not found: " + path.toAbsolutePath());
                }
                return MAPPER.readTree(Files.readAllBytes(path));
            }
            try (InputStream is = OpFlowDatasets.class.getClassLoader().getResourceAsStream(DEFAULT_RESOURCE)) {
                if (is == null) {
                    throw new IllegalStateException("Missing classpath dataset file: " + DEFAULT_RESOURCE);
                }
                return MAPPER.readTree(is);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read OP Flow JSON dataset configuration", e);
        }
    }

    public static ExecutionConfig getExecutionConfig() {
        JsonNode root = loadRoot();
        JsonNode exec = root.path("execution");

        int jsonExecutions = getInt(exec, "executions", 1);
        String jsonBrowser = getString(exec, "browser", "chromium");
        boolean jsonHeadless = getBoolean(exec, "headless", true);
        int jsonTimeout = getInt(exec, "timeoutMs", 60000);
        int jsonNavTimeout = getInt(exec, "navigationTimeoutMs", 120000);
        String jsonMode = getString(exec, "executionMode", "ui-hybrid");
        String jsonTz = getString(exec, "timezone", "Asia/Kolkata");

        com.medvista.qa.config.FrameworkConfig fw = com.medvista.qa.config.ConfigManager.getInstance().framework();
        int executions = OpFlowConfig.hasExplicitOverride("execution.count")
                ? OpFlowConfig.getInt("execution.count", jsonExecutions)
                : jsonExecutions;
        String browser = OpFlowConfig.hasExplicitOverride("browser")
                ? OpFlowConfig.getExplicitOverride("browser")
                : (fw.getBrowser() != null && !fw.getBrowser().trim().isEmpty() ? fw.getBrowser() : jsonBrowser);
        boolean headless = OpFlowConfig.hasExplicitOverride("headless")
                ? OpFlowConfig.getBoolean("headless", jsonHeadless)
                : fw.isHeadless();
        int timeoutMs = OpFlowConfig.hasExplicitOverride("default.timeout.ms")
                ? OpFlowConfig.getInt("default.timeout.ms", jsonTimeout)
                : jsonTimeout;
        int navTimeoutMs = OpFlowConfig.hasExplicitOverride("navigation.timeout.ms")
                ? OpFlowConfig.getInt("navigation.timeout.ms", jsonNavTimeout)
                : jsonNavTimeout;

        return new ExecutionConfig(executions, browser, headless, timeoutMs, navTimeoutMs, jsonMode, jsonTz);
    }

    public static OpFlowDataset getActiveDataset() {
        String override = OpFlowConfig.get("dataset");
        if (override.isEmpty()) {
            override = com.medvista.qa.config.ConfigManager.getInstance()
                    .resolveSetting("opflow.dataset", "MEDVISTA_OPFLOW_DATASET", "");
        }
        return getDataset(override);
    }

    public static OpFlowDataset getDataset(String requestedName) {
        JsonNode root = loadRoot();
        JsonNode datasets = root.path("datasets");
        if (datasets.isMissingNode() || !datasets.isObject()) {
            throw new IllegalStateException("Invalid op-flow-datasets.json: missing 'datasets' object");
        }
        String name = (requestedName == null || requestedName.trim().isEmpty())
                ? getString(root, "activeDataset", "default")
                : requestedName.trim();
        JsonNode ds = datasets.path(name);
        if (ds.isMissingNode() || !ds.isObject()) {
            throw new IllegalStateException("Dataset '" + name + "' not found in op-flow-datasets.json");
        }

        String description = getString(ds, "description", name);
        JsonNode doc = ds.path("doctor");
        DoctorDataset doctor = new DoctorDataset(
                OpFlowConfig.hasExplicitOverride("doctor.search") ? OpFlowConfig.getExplicitOverride("doctor.search") : getString(doc, "search", "Bhuvi"),
                OpFlowConfig.hasExplicitOverride("doctor.fullName") ? OpFlowConfig.getExplicitOverride("doctor.fullName") : getString(doc, "fullName", "Mr. Bhuvi Patil"),
                OpFlowConfig.hasExplicitOverride("doctor.specialty") ? OpFlowConfig.getExplicitOverride("doctor.specialty") : getString(doc, "specialty", "Cardiology"),
                OpFlowConfig.hasExplicitOverride("doctor.index") ? OpFlowConfig.getInt("doctor.index", 2) : getInt(doc, "index", 2),
                getString(doc, "usernameKey", "doctor.username"),
                getString(doc, "passwordKey", "doctor.password")
        );

        JsonNode appt = ds.path("appointment");
        AppointmentDataset appointment = new AppointmentDataset(
                resolveOverride("payment.mode", "MEDVISTA_OPFLOW_PAYMENT_MODE", getString(appt, "paymentMode", "Cash")));

        JsonNode cons = ds.path("consultation");
        ConsultationDataset consultation = new ConsultationDataset(
                resolveOverride("consultation.preferredMedication", "MEDVISTA_OPFLOW_PREFERRED_MED", getString(cons, "preferredMedication", "")),
                resolveOverride("consultation.dosage", "MEDVISTA_OPFLOW_MED_DOSAGE", getString(cons, "dosage", "10")),
                resolveOverride("consultation.frequency", "MEDVISTA_OPFLOW_MED_FREQUENCY", getString(cons, "frequency", "once")),
                resolveOverride("consultation.priority", "MEDVISTA_OPFLOW_MED_PRIORITY", getString(cons, "priority", "Routine")),
                resolveOverride("consultation.duration", "MEDVISTA_OPFLOW_MED_DURATION", getString(cons, "duration", "5")),
                getStringList(cons, "medSearchFallbacks", Arrays.asList("para", "mac", "amox", "pan", "tab"))
        );

        JsonNode phar = ds.path("pharmacy");
        PharmacyDataset pharmacy = new PharmacyDataset(
                resolveOverride("pharmacy.counter", "MEDVISTA_OPFLOW_PHARMACY_COUNTER", getString(phar, "counter", "OP PHARMACY")),
                resolveOverride("pharmacy.openingBalance", "MEDVISTA_OPFLOW_OPENING_BALANCE", getString(phar, "openingBalance", "0"))
        );

        JsonNode fdm = ds.path("fdmBilling");
        FdmBillingDataset fdmBilling = new FdmBillingDataset(
                resolveOverride("fdmBilling.preferredBillItem", "MEDVISTA_OPFLOW_BILL_ITEM", getString(fdm, "preferredBillItem", "")),
                getStringList(fdm, "billItemQueries", Arrays.asList("para", "tab", "con", "inj"))
        );

        LabOrdersDataset labOrders = parseLabOrders(ds);
        RadiologyOrdersDataset radiologyOrders = parseRadiologyOrders(ds);
        ServiceOrdersDataset serviceOrders = parseServiceOrders(ds);
        DirectVisitDataset directVisit = parseDirectVisit(ds);
        DirectVisitExistingPatientDataset directVisitExistingPatient = parseDirectVisitExistingPatient(ds);
        ServiceOrdersExistingPatientDataset serviceOrdersExistingPatient = parseServiceOrdersExistingPatient(ds);

        return new OpFlowDataset(name, description, doctor, appointment, consultation,
                pharmacy, fdmBilling, labOrders, radiologyOrders, serviceOrders, directVisit,
                directVisitExistingPatient, serviceOrdersExistingPatient);
    }

    public static OpFlowTestDataFactory.PatientProfile generateSyntheticPatient() {
        JsonNode root = loadRoot();
        JsonNode defaults = root.path("syntheticPatientDefaults");
        String gender = resolveOverride("patient.gender", "MEDVISTA_OPFLOW_PATIENT_GENDER", getString(defaults, "gender", "Male"));
        String defaultTitle = "Female".equalsIgnoreCase(gender.trim()) ? "Mrs." : getString(defaults, "title", "Mr.");
        String title = resolveOverride("patient.title", "MEDVISTA_OPFLOW_PATIENT_TITLE", defaultTitle);
        int minAge = OpFlowConfig.hasExplicitOverride("patient.minAge")
                ? OpFlowConfig.getInt("patient.minAge", getInt(defaults, "minAge", 20))
                : getInt(defaults, "minAge", 20);
        int maxAge = OpFlowConfig.hasExplicitOverride("patient.maxAge")
                ? OpFlowConfig.getInt("patient.maxAge", getInt(defaults, "maxAge", 65))
                : getInt(defaults, "maxAge", 65);
        String mobilePrefix = getString(defaults, "mobilePrefix", "92");
        String emailDomain = getString(defaults, "emailDomain", "medvista-qa.example.test");
        List<String> firstNames = getStringList(defaults, "firstNames",
                Arrays.asList("Aarav", "Rohan", "Vikram", "Kabir", "Siddharth", "Arjun", "Karthik", "Nikhil", "Rahul", "Aditya"));
        List<String> lastNames = getStringList(defaults, "lastNames",
                Arrays.asList("Sharma", "Patel", "Verma", "Reddy", "Nair", "Singh", "Gupta", "Joshi", "Kulkarni", "Das"));
        return OpFlowTestDataFactory.generateUniquePatient(title, gender, minAge, maxAge, mobilePrefix, emailDomain, firstNames, lastNames);
    }

    private static LabOrdersDataset parseLabOrders(JsonNode ds) {
        JsonNode lab = ds.path("labOrders");
        return new LabOrdersDataset(
                resolveOverride("labOrders.preferredTest", "MEDVISTA_OPFLOW_LAB_TEST", getString(lab, "preferredTest", "")),
                getStringList(lab, "testQueries", Arrays.asList("LFT", "TSH", "RFT", "HAEMOGLOBIN", "ALBUMIN", "AMYLASE", "BILIRUBIN", "POTASSIUM", "ESR", "CBC")),
                getStringList(lab, "excludedTestCodes", Arrays.asList("UHLBHE089", "UHLBHE087", "UHLBHE044", "UHLBHP", "UHLBMI", "UHLBCT", "UHLBMO")),
                getStringList(lab, "excludedKeywords", Arrays.asList("TC DC", "TC &ESR", "DC&ESR")),
                resolveOverride("labOrders.priority", "MEDVISTA_OPFLOW_LAB_PRIORITY", getString(lab, "priority", "Routine")),
                getString(lab, "collectionRemark", "Automated OP Lab Flow sample collected"),
                getString(lab, "receiveComment", "Automated Lab Sample Receipt"),
                getString(lab, "defaultNumericResult", "10"),
                getString(lab, "defaultTextResult", "Normal")
        );
    }

    private static RadiologyOrdersDataset parseRadiologyOrders(JsonNode ds) {
        JsonNode rad = ds.path("radiologyOrders");
        return new RadiologyOrdersDataset(
                resolveOverride("radiologyOrders.preferredTest", "MEDVISTA_OPFLOW_RAD_TEST", getString(rad, "preferredTest", "")),
                getStringList(rad, "testQueries", Arrays.asList("CT", "MRI", "ECG", "ULTRASOUND", "TMT")),
                getStringList(rad, "excludedTestCodes", Collections.<String>emptyList()),
                getStringList(rad, "excludedKeywords", Arrays.asList("CONTRAST", "ANAESTHESIA", "SEDATION")),
                resolveOverride("radiologyOrders.priority", "MEDVISTA_OPFLOW_RAD_PRIORITY", getString(rad, "priority", "Routine")),
                getString(rad, "conductRemark", "Automated RIS procedure conducted cleanly without complications."),
                getString(rad, "reportNotes", "Normal study. No significant abnormality detected."),
                resolveOverride("radiologyOrders.resultType", "MEDVISTA_OPFLOW_RAD_RESULT_TYPE", getString(rad, "resultType", "Normal"))
        );
    }

    private static ServiceOrdersDataset parseServiceOrders(JsonNode ds) {
        JsonNode svc = ds.path("serviceOrders");
        return new ServiceOrdersDataset(
                resolveOverride("serviceOrders.orderingPhysician", "MEDVISTA_OPFLOW_SERVICE_PHYSICIAN", getString(svc, "orderingPhysician", "Utkal Consultant")),
                getString(svc, "usernameKey", "service.doctor.username"),
                getString(svc, "passwordKey", "service.doctor.password"),
                resolveOverride("serviceOrders.labCategory", "MEDVISTA_OPFLOW_LAB_CATEGORY", getString(svc, "labCategory", "PATHOLOGY CHARGES")),
                resolveOverride("serviceOrders.preferredLabItem", "MEDVISTA_OPFLOW_SERVICE_LAB", getString(svc, "preferredLabItem", "")),
                getStringList(svc, "labItemQueries", Arrays.asList("LFT", "TSH", "RFT", "HAEMOGLOBIN", "ALBUMIN", "AMYLASE", "BILIRUBIN", "POTASSIUM", "ESR", "CBC")),
                resolveOverride("serviceOrders.radiologyCategory", "MEDVISTA_OPFLOW_RAD_CATEGORY", getString(svc, "radiologyCategory", "DIAGNOSTIC CHARGES")),
                resolveOverride("serviceOrders.preferredRadiologyItem", "MEDVISTA_OPFLOW_SERVICE_RAD", getString(svc, "preferredRadiologyItem", "")),
                getStringList(svc, "radiologyItemQueries", Arrays.asList("ECG", "TMT", "CT SCAN", "MRI", "USG")),
                getStringList(svc, "excludedItemCodes", Arrays.asList("UHLBHE089", "UHLBHE087", "UHLBHE044", "UHLBHP", "UHLBMI", "UHLBCT", "UHLBMO")),
                getStringList(svc, "excludedKeywords", Arrays.asList("TC DC", "TC &ESR", "DC&ESR", "CONTRAST", "ANAESTHESIA", "SEDATION")),
                resolveOverride("serviceOrders.paymentMode", "MEDVISTA_OPFLOW_PAYMENT_MODE", getString(svc, "paymentMode", "Cash"))
        );
    }

    private static DirectVisitDataset parseDirectVisit(JsonNode ds) {
        JsonNode dv = ds.path("directVisit");
        return new DirectVisitDataset(
                resolveOverride("directVisit.specialization", "MEDVISTA_OPFLOW_DIRECT_SPECIALTY", getString(dv, "specialization", "Cardiology")),
                resolveOverride("directVisit.doctorSearch", "MEDVISTA_OPFLOW_DIRECT_DOCTOR", getString(dv, "doctorSearch", "akash")),
                resolveOverride("directVisit.doctorFullName", "MEDVISTA_OPFLOW_DIRECT_DOCTOR_NAME", getString(dv, "doctorFullName", "Dr. Akash Doctor")),
                getString(dv, "usernameKey", "doctor.akash.username"),
                getString(dv, "passwordKey", "doctor.akash.password"),
                resolveOverride("directVisit.payerType", "MEDVISTA_OPFLOW_DIRECT_PAYER", getString(dv, "payerType", "Selfpay")),
                resolveOverride("directVisit.conductMode", "MEDVISTA_OPFLOW_DIRECT_CONDUCT", getString(dv, "conductMode", "In Person")),
                resolveOverride("directVisit.visitType", "MEDVISTA_OPFLOW_DIRECT_VISIT_TYPE", getString(dv, "visitType", "First Visit")),
                getInt(dv, "maxRegistrationFeeAttempts", 5)
        );
    }

    private static DirectVisitExistingPatientDataset parseDirectVisitExistingPatient(JsonNode ds) {
        JsonNode dv = ds.path("directVisitExistingPatient");
        String explicitUhid = resolveOverride("directVisit.existingPatient", "MEDVISTA_OPFLOW_DIRECT_EXISTING_UHID", "");
        if (explicitUhid.isEmpty()) {
            explicitUhid = resolveOverride("patient.uhid", "MEDVISTA_OPFLOW_PATIENT_UHID", getString(dv, "existingPatientUhid", ""));
        }
        return new DirectVisitExistingPatientDataset(
                explicitUhid,
                getStringList(dv, "existingPatientQueries", Arrays.asList("2026059", "202605", "2026", "Aarav", "Rohan", "Nikhil", "Rahul")),
                resolveOverride("directVisit.specialization", "MEDVISTA_OPFLOW_DIRECT_SPECIALTY", getString(dv, "specialization", "Cardiology")),
                resolveOverride("directVisit.doctorSearch", "MEDVISTA_OPFLOW_DIRECT_DOCTOR", getString(dv, "doctorSearch", "akash")),
                resolveOverride("directVisit.doctorFullName", "MEDVISTA_OPFLOW_DIRECT_DOCTOR_NAME", getString(dv, "doctorFullName", "Dr. Akash Doctor")),
                getString(dv, "usernameKey", "doctor.akash.username"),
                getString(dv, "passwordKey", "doctor.akash.password"),
                resolveOverride("directVisit.payerType", "MEDVISTA_OPFLOW_DIRECT_PAYER", getString(dv, "payerType", "Selfpay")),
                resolveOverride("directVisit.conductMode", "MEDVISTA_OPFLOW_DIRECT_CONDUCT", getString(dv, "conductMode", "In Person")),
                resolveOverride("directVisit.visitType", "MEDVISTA_OPFLOW_DIRECT_VISIT_TYPE", getString(dv, "visitType", "Follow Up Visit")),
                getBoolean(dv, "requireRegistrationFee", false),
                getInt(dv, "maxRegistrationFeeAttempts", 2)
        );
    }

    private static ServiceOrdersExistingPatientDataset parseServiceOrdersExistingPatient(JsonNode ds) {
        JsonNode svc = ds.path("serviceOrdersExistingPatient");
        String explicitUhid = resolveOverride("service.existingPatient", "MEDVISTA_OPFLOW_SERVICE_EXISTING_UHID", "");
        if (explicitUhid.isEmpty()) {
            explicitUhid = resolveOverride("patient.uhid", "MEDVISTA_OPFLOW_PATIENT_UHID", getString(svc, "existingPatientUhid", ""));
        }
        return new ServiceOrdersExistingPatientDataset(
                explicitUhid,
                getStringList(svc, "existingPatientQueries", Arrays.asList("2026059", "202605", "2026", "Aarav", "Rohan", "Nikhil", "Rahul")),
                resolveOverride("serviceOrders.orderingPhysician", "MEDVISTA_OPFLOW_SERVICE_PHYSICIAN", getString(svc, "orderingPhysician", "Utkal Consultant")),
                getString(svc, "usernameKey", "service.doctor.username"),
                getString(svc, "passwordKey", "service.doctor.password"),
                resolveOverride("serviceOrders.labCategory", "MEDVISTA_OPFLOW_LAB_CATEGORY", getString(svc, "labCategory", "PATHOLOGY CHARGES")),
                resolveOverride("serviceOrders.preferredLabItem", "MEDVISTA_OPFLOW_SERVICE_LAB", getString(svc, "preferredLabItem", "")),
                getStringList(svc, "labItemQueries", Arrays.asList("LFT", "TSH", "RFT", "HAEMOGLOBIN", "ALBUMIN", "AMYLASE", "BILIRUBIN", "POTASSIUM", "ESR", "CBC")),
                resolveOverride("serviceOrders.radiologyCategory", "MEDVISTA_OPFLOW_RAD_CATEGORY", getString(svc, "radiologyCategory", "DIAGNOSTIC CHARGES")),
                resolveOverride("serviceOrders.preferredRadiologyItem", "MEDVISTA_OPFLOW_SERVICE_RAD", getString(svc, "preferredRadiologyItem", "")),
                getStringList(svc, "radiologyItemQueries", Arrays.asList("ECG", "TMT", "CT SCAN", "MRI", "USG")),
                getStringList(svc, "excludedItemCodes", Arrays.asList("UHLBHE089", "UHLBHE087", "UHLBHE044", "UHLBHP", "UHLBMI", "UHLBCT", "UHLBMO")),
                getStringList(svc, "excludedKeywords", Arrays.asList("TC DC", "TC &ESR", "DC&ESR", "CONTRAST", "ANAESTHESIA", "SEDATION")),
                resolveOverride("serviceOrders.paymentMode", "MEDVISTA_OPFLOW_PAYMENT_MODE", getString(svc, "paymentMode", "Cash"))
        );
    }

    private static String resolveOverride(String sysPropKey, String envKey, String fallback) {
        String val = com.medvista.qa.config.ConfigManager.getInstance().resolveSetting(sysPropKey, envKey, fallback);
        return (val == null || val.trim().isEmpty()) ? fallback : val.trim();
    }

    private static String getString(JsonNode node, String field, String fallback) {
        if (node == null || node.isMissingNode() || !node.hasNonNull(field)) {
            return fallback;
        }
        String val = node.get(field).asText("");
        return val.isEmpty() ? fallback : val;
    }

    private static int getInt(JsonNode node, String field, int fallback) {
        if (node == null || node.isMissingNode() || !node.hasNonNull(field)) {
            return fallback;
        }
        return node.get(field).asInt(fallback);
    }

    private static boolean getBoolean(JsonNode node, String field, boolean fallback) {
        if (node == null || node.isMissingNode() || !node.hasNonNull(field)) {
            return fallback;
        }
        return node.get(field).asBoolean(fallback);
    }

    private static List<String> getStringList(JsonNode node, String field, List<String> fallback) {
        if (node == null || node.isMissingNode() || !node.hasNonNull(field) || !node.get(field).isArray()) {
            return fallback;
        }
        List<String> out = new ArrayList<String>();
        for (JsonNode item : node.get(field)) {
            String s = item.asText("").trim();
            if (!s.isEmpty()) {
                out.add(s);
            }
        }
        return out.isEmpty() ? fallback : Collections.unmodifiableList(out);
    }
}
