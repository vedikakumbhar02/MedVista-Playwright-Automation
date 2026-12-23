package com.medvista.qa.opflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.medvista.qa.core.ScenarioContext;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Request;
import com.microsoft.playwright.Response;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Passive Playwright network inspector using Jackson (Java 11).
 * Captures runtime auth tokens transiently in memory, extracts live IDs across all 5 OP flows
 * into {@link OpFlowContext} and {@link ScenarioContext}, and masks tokens, passwords, and PII on export.
 */
public class OpFlowNetworkInspector {

    private static final Logger LOG = LogManager.getLogger(OpFlowNetworkInspector.class);
    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private static final Set<String> SENSITIVE_KEYS = new HashSet<String>(Arrays.asList(
            "password", "pass", "pwd", "secret", "client_secret",
            "token", "access_token", "refresh_token", "id_token",
            "authorization", "cookie", "set-cookie", "x-api-key",
            "firstname", "first_name", "lastname", "last_name", "patientname",
            "fullname", "email", "mobileno", "phone", "aadhaar", "ssn", "dob"
    ));

    private static final Pattern TOKEN_KV_PATTERN = Pattern.compile(
            "(\"(?:password|access_token|refresh_token|token|secret)\"\\s*:\\s*\")([^\"]+)(\")",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern JWT_PATTERN = Pattern.compile(
            "eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}");

    public static final class ApiExchange {
        public String timestamp;
        public String method;
        public String url;
        public String resourceType;
        public int status;
        public Map<String, String> requestHeaders = new LinkedHashMap<String, String>();
        public String requestPayload;
        public String responseBody;
        public boolean serverOrClientError;
    }

    private final OpFlowContext flowContext;
    private final List<ApiExchange> exchanges = Collections.synchronizedList(new ArrayList<ApiExchange>());
    private boolean attached;

    public OpFlowNetworkInspector(OpFlowContext flowContext) {
        this.flowContext = flowContext;
    }

    public synchronized void attachToContext(BrowserContext context) {
        if (attached || context == null) {
            return;
        }
        attached = true;
        context.onResponse(this::onResponse);
    }

    private void onResponse(Response response) {
        try {
            Request request = response.request();
            String rType = request.resourceType();
            if (!"xhr".equalsIgnoreCase(rType) && !"fetch".equalsIgnoreCase(rType)) {
                return;
            }
            ApiExchange ex = new ApiExchange();
            ex.timestamp = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_TIME);
            ex.method = request.method();
            ex.url = response.url();
            ex.resourceType = rType;
            ex.status = response.status();
            ex.serverOrClientError = ex.status >= 400;

            Map<String, String> hdrs = request.headers();
            if (hdrs != null) {
                for (Map.Entry<String, String> e : hdrs.entrySet()) {
                    String k = e.getKey();
                    if (k == null) {
                        continue;
                    }
                    String lk = k.toLowerCase(Locale.ROOT);
                    if ("authorization".equals(lk) && e.getValue() != null && e.getValue().startsWith("Bearer ")) {
                        if (flowContext != null) {
                            flowContext.setAuthorizationToken(e.getValue().substring(7).trim());
                        }
                    }
                    if ("authorization".equals(lk) || "content-type".equals(lk) || "accept".equals(lk)) {
                        ex.requestHeaders.put(k, lk.contains("authorization") ? "***MASKED***" : e.getValue());
                    }
                }
            }

            ex.requestPayload = sanitizeBody(request.postData());
            String rawText = "";
            try {
                rawText = response.text();
            } catch (Exception ignored) {
            }
            extractAuthTokensInMemory(ex.url, ex.status, rawText);
            ex.responseBody = rawText.isEmpty() ? "<unavailable>" : sanitizeBody(rawText);

            exchanges.add(ex);
            extractDynamicIds(ex.url, ex.status, rawText);
        } catch (Exception ignored) {
        }
    }

    private void extractAuthTokensInMemory(String url, int status, String rawText) {
        if (flowContext == null || status < 200 || status >= 300 || rawText == null || rawText.isEmpty()) {
            return;
        }
        if (url != null && url.contains("/ltauth/login")) {
            try {
                JsonNode root = MAPPER.readTree(rawText);
                String token = firstNonEmpty(root, "access_token", "token");
                String refresh = firstNonEmpty(root, "refresh_token");
                if (!token.isEmpty()) {
                    flowContext.setAuthorizationToken(token);
                }
                if (!refresh.isEmpty()) {
                    flowContext.setRefreshToken(refresh);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void extractDynamicIds(String url, int status, String rawText) {
        if (flowContext == null || url == null || status < 200 || status >= 300 || rawText == null || rawText.isEmpty()) {
            return;
        }
        try {
            if (!rawText.trim().startsWith("{") && !rawText.trim().startsWith("[")) {
                return;
            }
            JsonNode root = MAPPER.readTree(rawText);
            JsonNode data = root.has("data") ? root.get("data") : root;

            if (url.contains("/quick/register") || url.contains("/quick/match")) {
                String mpi = findFirstField(data, "mpi", "mrn");
                String patId = findFirstField(data, "patientId", "corePatientId", "id");
                if (!mpi.isEmpty() || !patId.isEmpty()) {
                    flowContext.recordPatient(mpi, patId);
                    if (!mpi.isEmpty()) ScenarioContext.put("opflow.mri", mpi);
                    if (!patId.isEmpty()) ScenarioContext.put("opflow.patientId", patId);
                }
            }
            if (url.contains("/book/appointment") || url.contains("/direct/visit") || url.contains("/mark/arrive")) {
                String apptId = findFirstField(data, "appointmentId", "id");
                String encId = findFirstField(data, "encounterId", "coreEncounterId");
                String slotId = findFirstField(data, "slotId");
                String pracId = findFirstField(data, "practitionerId", "physicianId", "doctorId");
                flowContext.recordAppointment(apptId, slotId, encId, pracId, flowContext.appointmentDetails);
                if (!encId.isEmpty()) ScenarioContext.put("opflow.encounterId", encId);
            }
            if (url.contains("/medication/order") || url.contains("/lab/order") || url.contains("/rad/order")) {
                String presId = findFirstField(data, "prescriptionId", "prescriptionOrderEventId");
                String ordId = findFirstField(data, "medicationOrderId", "orderId", "id");
                String medId = findFirstField(data, "medicationId", "catalogueItemId");
                if (!presId.isEmpty()) flowContext.prescriptionId = presId;
                if (!ordId.isEmpty()) flowContext.medicationOrderId = ordId;
                if (!medId.isEmpty()) flowContext.medicationId = medId;
            }
            if (url.contains("/user/active/shift") || url.contains("/start/shift")) {
                String sId = findFirstField(data, "id", "shiftId");
                String sNum = findFirstField(data, "shiftNumber");
                String cId = findFirstField(data, "counterId", "mdmHisLocationId");
                if (!sId.isEmpty()) flowContext.shiftId = sId;
                if (!sNum.isEmpty()) flowContext.shiftNumber = sNum;
                if (!cId.isEmpty()) {
                    flowContext.counterId = cId;
                    flowContext.pharmacyId = cId;
                }
            }
            if (url.contains("/confirm/payment") || url.contains("/confirm/service/order") || url.contains("/pharmacy/counter/payment")) {
                String billId = findFirstField(data, "billId", "salesOrderId", "id");
                String invId = findFirstField(data, "invoiceId");
                String payId = findFirstField(data, "paymentId");
                String rec = findFirstField(data, "receiptNumber");
                String total = findFirstField(data, "netPayable", "totalAmount", "amount");
                if (!billId.isEmpty()) {
                    flowContext.billId = billId;
                    flowContext.fdmBillingId = billId;
                }
                if (!invId.isEmpty()) flowContext.invoiceId = invId;
                if (!payId.isEmpty()) flowContext.paymentId = payId;
                if (!rec.isEmpty()) flowContext.receiptNumber = rec;
                if (!total.isEmpty()) flowContext.totalPayableAmount = total;
            }
            if (url.contains("/phlebotomy/sample/collection")) {
                String sampleNo = findFirstField(data, "sampleNumber", "sampleNo");
                if (!sampleNo.isEmpty()) flowContext.sampleNumber = sampleNo;
            }
        } catch (Exception ignored) {
        }
    }

    private static String firstNonEmpty(JsonNode node, String... keys) {
        for (String k : keys) {
            if (node.hasNonNull(k)) {
                String val = node.get(k).asText("").trim();
                if (!val.isEmpty()) return val;
            }
        }
        return "";
    }

    private static String findFirstField(JsonNode node, String... keys) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return "";
        }
        if (node.isObject()) {
            for (String k : keys) {
                if (node.hasNonNull(k) && node.get(k).isValueNode()) {
                    String val = node.get(k).asText("").trim();
                    if (!val.isEmpty() && !"0".equals(val)) return val;
                }
            }
            Iterator<JsonNode> elements = node.elements();
            while (elements.hasNext()) {
                String nested = findFirstField(elements.next(), keys);
                if (!nested.isEmpty()) return nested;
            }
        } else if (node.isArray()) {
            for (JsonNode item : node) {
                String nested = findFirstField(item, keys);
                if (!nested.isEmpty()) return nested;
            }
        }
        return "";
    }

    public List<ApiExchange> getExchanges() {
        synchronized (exchanges) {
            return new ArrayList<ApiExchange>(exchanges);
        }
    }

    public String getSummaryLine() {
        List<ApiExchange> copy = getExchanges();
        int total = copy.size();
        int ok = 0;
        int clientErr = 0;
        int serverErr = 0;
        for (ApiExchange e : copy) {
            if (e.status >= 500) serverErr++;
            else if (e.status >= 400) clientErr++;
            else ok++;
        }
        return String.format("Total XHR/Fetch: %d (2xx/3xx: %d | 4xx: %d | 5xx: %d)", total, ok, clientErr, serverErr);
    }

    public String getStatusSummaryLine() {
        return getSummaryLine();
    }

    public Path exportSanitizedReport() {
        return writeInspectionReport();
    }

    public Path writeInspectionReport() {
        String dirCfg = OpFlowConfig.get("reports.dir");
        Path reportsDir = Paths.get(dirCfg.isEmpty() ? "target/opflow-reports" : dirCfg);
        try {
            Files.createDirectories(reportsDir);
            String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
            Path out = reportsDir.resolve("api-inspection-" + ts + ".json");
            Map<String, Object> payload = new LinkedHashMap<String, Object>();
            payload.put("generatedAt", LocalDateTime.now().toString());
            payload.put("summary", getSummaryLine());
            payload.put("exchanges", getExchanges());
            String json = MAPPER.writeValueAsString(payload);
            Files.write(out, json.getBytes(StandardCharsets.UTF_8));
            LOG.info("Sanitized API inspection report written to {}", out.toAbsolutePath());
            return out.toAbsolutePath();
        } catch (IOException e) {
            LOG.warn("Failed to write API inspection report: {}", e.getMessage());
            return null;
        }
    }

    public static String sanitizeBody(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 8000) {
            trimmed = trimmed.substring(0, 8000) + "...[TRUNCATED]";
        }
        try {
            JsonNode node = MAPPER.readTree(trimmed);
            maskNode(node);
            return MAPPER.writeValueAsString(node);
        } catch (Exception ignored) {
            String masked = TOKEN_KV_PATTERN.matcher(trimmed).replaceAll("$1***MASKED***$3");
            return JWT_PATTERN.matcher(masked).replaceAll("***JWT_MASKED***");
        }
    }

    private static void maskNode(JsonNode node) {
        if (node == null) return;
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            Iterator<String> names = obj.fieldNames();
            List<String> keys = new ArrayList<String>();
            while (names.hasNext()) keys.add(names.next());
            for (String k : keys) {
                String lk = k.toLowerCase(Locale.ROOT);
                JsonNode child = obj.get(k);
                if (SENSITIVE_KEYS.contains(lk) || lk.contains("password") || lk.contains("secret") || lk.contains("token")) {
                    obj.put(k, "***MASKED***");
                } else {
                    maskNode(child);
                }
            }
        } else if (node.isArray()) {
            ArrayNode arr = (ArrayNode) node;
            for (JsonNode child : arr) maskNode(child);
        }
    }
}
