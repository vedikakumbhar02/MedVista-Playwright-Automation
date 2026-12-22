package com.medvista.qa.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.cdimascio.dotenv.Dotenv;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Strongly-typed, config-driven parameters for the IP Admission -> Clinical -> Billing -> Final Discharge flow.
 *
 * <p>Precedence (highest to lowest):
 * <ol>
 *   <li>JVM system properties (e.g. {@code -Dflow.serviceItemCount=5}, {@code -DflowConfig=path/to/custom.json})</li>
 *   <li>OS environment variables / gitignored {@code .env} (e.g. {@code MEDVISTA_FLOW_SERVICE_ITEM_COUNT=5})</li>
 *   <li>Versioned JSON fixture {@code testdata/ip-clinical-defaults.json}</li>
 * </ol>
 */
public final class IpFlowConfig {

    private static final String DEFAULT_RESOURCE = "testdata/ip-clinical-defaults.json";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Dotenv DOTENV = Dotenv.configure().ignoreIfMissing().ignoreIfMalformed().load();

    private final String careSetting;
    private final String department;
    private final String specialityIdentifier;
    private final String payerType;
    private final String payerDisplayFallback;
    private final String preferredWard;
    private final String preferredBedCategory;
    private final String physicianQuery;
    private final String physicianDisplay;
    private final String admissionWardType;

    private final int dischargeTypeId;
    private final String dischargeTypeName;
    private final String dischargeTypeIdentifier;
    private final String dischargeSummaryFilter;
    private final List<String> requiredClearanceDepartments;

    private final long defaultPriceBookId;
    private final int serviceItemCount;
    private final double minBillAmount;
    private final boolean preferExpensiveLabItems;
    private final List<String> preferredBillingCategories;
    private final List<String> excludeItemKeywords;
    private final String expectedInvoicePrefix;

    private IpFlowConfig(JsonNode root) {
        JsonNode adm = root.path("admission");
        JsonNode dis = root.path("discharge");
        JsonNode bil = root.path("billing");

        this.careSetting = resolveString("flow.careSetting", "MEDVISTA_FLOW_CARE_SETTING",
                adm.path("careSetting").asText("IP"));
        this.department = resolveString("flow.department", "MEDVISTA_FLOW_DEPARTMENT",
                adm.path("department").asText("General Medicine"));
        this.specialityIdentifier = resolveString("flow.specialityIdentifier", "MEDVISTA_FLOW_SPECIALITY_ID",
                adm.path("specialityIdentifier").asText("Gen-Med"));
        this.payerType = resolveString("flow.payerType", "MEDVISTA_FLOW_PAYER_TYPE",
                adm.path("payerType").asText("SP"));
        this.payerDisplayFallback = resolveString("flow.payerDisplayFallback", "MEDVISTA_FLOW_PAYER_DISPLAY",
                adm.path("payerDisplayFallback").asText("Selfpay"));
        this.preferredWard = resolveString("flow.preferredWard", "MEDVISTA_FLOW_PREFERRED_WARD",
                adm.path("preferredWard").asText("GENERAL WARD B4"));
        this.preferredBedCategory = resolveString("flow.preferredBedCategory", "MEDVISTA_FLOW_BED_CATEGORY",
                adm.path("preferredBedCategory").asText("General Ward"));
        this.physicianQuery = resolveString("flow.physicianQuery", "MEDVISTA_FLOW_PHYSICIAN_QUERY",
                adm.path("physicianQuery").asText("Akshata"));
        this.physicianDisplay = resolveString("flow.physicianDisplay", "MEDVISTA_FLOW_PHYSICIAN_DISPLAY",
                adm.path("physicianDisplay").asText("Mrs. Akshata Dolli"));
        this.admissionWardType = resolveString("flow.admissionWardType", "MEDVISTA_FLOW_ADMISSION_WARD_TYPE",
                adm.path("admissionWardType").asText("Direct Admission"));

        this.dischargeTypeId = resolveInt("flow.dischargeTypeId", "MEDVISTA_FLOW_DISCHARGE_TYPE_ID",
                dis.path("dischargeTypeId").asInt(1610));
        this.dischargeTypeName = resolveString("flow.dischargeTypeName", "MEDVISTA_FLOW_DISCHARGE_TYPE_NAME",
                dis.path("dischargeTypeName").asText("Discharge to Home"));
        this.dischargeTypeIdentifier = resolveString("flow.dischargeTypeIdentifier", "MEDVISTA_FLOW_DISCHARGE_TYPE_IDENTIFIER",
                dis.path("dischargeTypeIdentifier").asText("dis-on-home"));
        this.dischargeSummaryFilter = resolveString("flow.dischargeSummaryFilter", "MEDVISTA_FLOW_SUMMARY_FILTER",
                dis.path("dischargeSummaryFilter").asText("Final Discharge Completed"));
        this.requiredClearanceDepartments = resolveList("flow.requiredClearanceDepartments",
                "MEDVISTA_FLOW_CLEARANCE_DEPARTMENTS",
                readStringList(dis.path("requiredClearanceDepartments"),
                        List.of("Lab", "Radiology", "Physiotherapy", "Haemodialysis", "OT", "Diet", "Clinical")));

        this.defaultPriceBookId = resolveLong("flow.defaultPriceBookId", "MEDVISTA_FLOW_PRICE_BOOK_ID",
                bil.path("defaultPriceBookId").asLong(21L));
        this.serviceItemCount = resolveInt("flow.serviceItemCount", "MEDVISTA_FLOW_SERVICE_ITEM_COUNT",
                bil.path("serviceItemCount").asInt(10));
        this.minBillAmount = resolveDouble("flow.minBillAmount", "MEDVISTA_FLOW_MIN_BILL_AMOUNT",
                bil.path("minBillAmount").asDouble(10000.0));
        this.preferExpensiveLabItems = resolveBoolean("flow.preferExpensiveLabItems", "MEDVISTA_FLOW_PREFER_EXPENSIVE_LAB",
                bil.path("preferExpensiveLabItems").asBoolean(true));
        this.preferredBillingCategories = resolveList("flow.preferredBillingCategories",
                "MEDVISTA_FLOW_BILLING_CATEGORIES",
                readStringList(bil.path("preferredBillingCategories"), List.of("Laboratory", "PATHOLOGY CHARGES")));
        this.excludeItemKeywords = resolveList("flow.excludeItemKeywords", "MEDVISTA_FLOW_EXCLUDE_ITEM_KEYWORDS",
                readStringList(bil.path("excludeItemKeywords"), List.of("brought forward")));
        this.expectedInvoicePrefix = resolveString("flow.expectedInvoicePrefix", "MEDVISTA_FLOW_INVOICE_PREFIX",
                bil.path("expectedInvoicePrefix").asText("INVS"));
    }

    public static IpFlowConfig load() {
        String customPath = resolveRaw("flowConfig", "MEDVISTA_FLOW_CONFIG");
        if (customPath != null && !customPath.isBlank()) {
            Path filePath = Path.of(customPath);
            if (Files.exists(filePath)) {
                try (InputStream is = Files.newInputStream(filePath)) {
                    return new IpFlowConfig(MAPPER.readTree(is));
                } catch (IOException e) {
                    throw new IllegalStateException("Failed to load flow config file: " + customPath, e);
                }
            }
            return loadFromClasspath(customPath);
        }
        return loadFromClasspath(DEFAULT_RESOURCE);
    }

    private static IpFlowConfig loadFromClasspath(String resource) {
        try (InputStream is = IpFlowConfig.class.getClassLoader().getResourceAsStream(resource)) {
            if (is == null) {
                return new IpFlowConfig(MAPPER.createObjectNode());
            }
            return new IpFlowConfig(MAPPER.readTree(is));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read flow config resource: " + resource, e);
        }
    }

    private static String resolveRaw(String sysProp, String envKey) {
        String prop = System.getProperty(sysProp);
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        String dotenv = DOTENV.get(envKey);
        if (dotenv != null && !dotenv.isBlank()) {
            return dotenv.trim();
        }
        return null;
    }

    private static String resolveString(String sysProp, String envKey, String fallback) {
        String raw = resolveRaw(sysProp, envKey);
        return raw != null ? raw : fallback;
    }

    private static int resolveInt(String sysProp, String envKey, int fallback) {
        String raw = resolveRaw(sysProp, envKey);
        return raw != null ? Integer.parseInt(raw) : fallback;
    }

    private static long resolveLong(String sysProp, String envKey, long fallback) {
        String raw = resolveRaw(sysProp, envKey);
        return raw != null ? Long.parseLong(raw) : fallback;
    }

    private static double resolveDouble(String sysProp, String envKey, double fallback) {
        String raw = resolveRaw(sysProp, envKey);
        return raw != null ? Double.parseDouble(raw) : fallback;
    }

    private static boolean resolveBoolean(String sysProp, String envKey, boolean fallback) {
        String raw = resolveRaw(sysProp, envKey);
        return raw != null ? Boolean.parseBoolean(raw) : fallback;
    }

    private static List<String> resolveList(String sysProp, String envKey, List<String> fallback) {
        String raw = resolveRaw(sysProp, envKey);
        if (raw == null) {
            return Collections.unmodifiableList(fallback);
        }
        List<String> parsed = Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        return Collections.unmodifiableList(parsed.isEmpty() ? fallback : parsed);
    }

    private static List<String> readStringList(JsonNode node, List<String> fallback) {
        if (node == null || !node.isArray() || node.isEmpty()) {
            return fallback;
        }
        List<String> result = new ArrayList<>();
        for (JsonNode n : node) {
            String val = n.asText("").trim();
            if (!val.isEmpty()) {
                result.add(val);
            }
        }
        return result.isEmpty() ? fallback : result;
    }

    public String getCareSetting() { return careSetting; }
    public String getDepartment() { return department; }
    public String getSpecialityIdentifier() { return specialityIdentifier; }
    public String getPayerType() { return payerType; }
    public String getPayerDisplayFallback() { return payerDisplayFallback; }
    public String getPreferredWard() { return preferredWard; }
    public String getPreferredBedCategory() { return preferredBedCategory; }
    public String getPhysicianQuery() { return physicianQuery; }
    public String getPhysicianDisplay() { return physicianDisplay; }
    public String getAdmissionWardType() { return admissionWardType; }
    public int getDischargeTypeId() { return dischargeTypeId; }
    public String getDischargeTypeName() { return dischargeTypeName; }
    public String getDischargeTypeIdentifier() { return dischargeTypeIdentifier; }
    public String getDischargeSummaryFilter() { return dischargeSummaryFilter; }
    public List<String> getRequiredClearanceDepartments() { return requiredClearanceDepartments; }
    public long getDefaultPriceBookId() { return defaultPriceBookId; }
    public int getServiceItemCount() { return serviceItemCount; }
    public double getMinBillAmount() { return minBillAmount; }
    public boolean isPreferExpensiveLabItems() { return preferExpensiveLabItems; }
    public List<String> getPreferredBillingCategories() { return preferredBillingCategories; }
    public List<String> getExcludeItemKeywords() { return excludeItemKeywords; }
    public String getExpectedInvoicePrefix() { return expectedInvoicePrefix; }
}
