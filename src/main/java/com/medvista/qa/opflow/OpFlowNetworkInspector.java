package com.medvista.qa.opflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
 * Masks tokens, credentials, and PII before persisting sanitized API logs.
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
                    if ("authorization".equals(lk) || "content-type".equals(lk) || "accept".equals(lk)) {
                        ex.requestHeaders.put(k, lk.contains("authorization") ? "***MASKED***" : e.getValue());
                    }
                }
            }

            ex.requestPayload = sanitizeBody(request.postData());
            try {
                ex.responseBody = sanitizeBody(response.text());
            } catch (Exception ignored) {
                ex.responseBody = "<unavailable>";
            }

            exchanges.add(ex);
            extractIds(ex);
        } catch (Exception ignored) {
        }
    }

    private void extractIds(ApiExchange ex) {
        if (flowContext == null || ex.url == null) {
            return;
        }
        if (ex.url.contains("/quick/register") && ex.status >= 200 && ex.status < 300 && ex.responseBody != null) {
            Matcher m = Pattern.compile("\"mpi\"\\s*:\\s*\"(\\d+)\"").matcher(ex.responseBody);
            if (m.find()) {
                flowContext.recordPatient(m.group(1), flowContext.patientId);
            }
        }
        if ((ex.url.contains("/opd/confirm/payment") || ex.url.contains("/confirm/service/order"))
                && ex.status >= 200 && ex.status < 300 && ex.responseBody != null) {
            Matcher billM = Pattern.compile("\"billId\"\\s*:\\s*\"?([A-Za-z0-9/_-]+)\"?").matcher(ex.responseBody);
            if (billM.find()) {
                flowContext.billId = billM.group(1);
                flowContext.fdmBillingId = billM.group(1);
            }
        }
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
            if (e.status >= 500) {
                serverErr++;
            } else if (e.status >= 400) {
                clientErr++;
            } else {
                ok++;
            }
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
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            Iterator<String> names = obj.fieldNames();
            List<String> keys = new ArrayList<String>();
            while (names.hasNext()) {
                keys.add(names.next());
            }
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
            for (JsonNode child : arr) {
                maskNode(child);
            }
        }
    }
}
