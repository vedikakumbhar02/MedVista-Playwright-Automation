package com.medvista.qa.opflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.MasterDataResolver;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Page;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Layer 3 (Live Master-Data Discovery) for OP Flow workflows.
 * Queries live backend endpoints using the active Playwright session's captured bearer token
 * (or {@link MasterDataResolver}) so physicians, pharmacy counters/shifts, and encounter items
 * are discovered dynamically instead of relying on stale assumptions.
 */
public final class OpFlowMasterDataResolver {

    private static final Logger LOG = LogManager.getLogger(OpFlowMasterDataResolver.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private OpFlowMasterDataResolver() {
    }

    public static Optional<String> resolveActivePhysician(String preferredDisplay) {
        try {
            ApiClient client = new ApiClient();
            return new MasterDataResolver(client).resolveActiveAdmittingPhysician(preferredDisplay);
        } catch (Exception e) {
            LOG.debug("API active physician discovery skipped: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public static void discoverActivePharmacyShift(Page page, String adminUsername, OpFlowContext flowContext) {
        if (page == null || flowContext == null || flowContext.getAuthorizationToken() == null
                || adminUsername == null || adminUsername.trim().isEmpty()) {
            return;
        }
        try {
            EnvironmentConfig env = ConfigManager.getInstance().environment();
            String url = env.getApiBaseUrl() + "/ipd/opd/user/active/shift?userName="
                    + adminUsername.trim() + "&shiftSource=PHARMACY";
            APIRequestContext req = page.context().request();
            APIResponse resp = req.get(url, com.microsoft.playwright.options.RequestOptions.create()
                    .setHeader("Authorization", "Bearer " + flowContext.getAuthorizationToken()));
            if (resp.status() >= 200 && resp.status() < 300) {
                JsonNode root = MAPPER.readTree(resp.text());
                JsonNode data = root.path("data");
                if (data.isObject() && !data.isEmpty()) {
                    if (data.hasNonNull("id")) {
                        flowContext.shiftId = data.get("id").asText();
                    }
                    if (data.hasNonNull("shiftNumber")) {
                        flowContext.shiftNumber = data.get("shiftNumber").asText();
                    }
                    if (data.hasNonNull("mdmHisLocationId")) {
                        flowContext.counterId = data.get("mdmHisLocationId").asText();
                        flowContext.pharmacyId = flowContext.counterId;
                    }
                    String counterName = data.path("counterName").asText("");
                    LOG.info("Live Pharmacy Shift Discovery: shiftNumber={}, counterName={}, counterId={}",
                            flowContext.shiftNumber, counterName, flowContext.counterId);
                }
            }
        } catch (Exception e) {
            LOG.debug("Live pharmacy shift lookup skipped: {}", e.getMessage());
        }
    }

    public static String discoverOpPharmacyCounterName(Page page, String preferredCounter, OpFlowContext flowContext) {
        if (page == null || flowContext == null || flowContext.getAuthorizationToken() == null) {
            return preferredCounter;
        }
        try {
            EnvironmentConfig env = ConfigManager.getInstance().environment();
            String url = env.getApiBaseUrl() + "/ipd/opd/counters?siteId=" + env.getSiteId()
                    + "&billingSource=PHARMACY&coreUserId=" + env.getCustomerId();
            APIResponse resp = page.context().request().get(url,
                    com.microsoft.playwright.options.RequestOptions.create()
                            .setHeader("Authorization", "Bearer " + flowContext.getAuthorizationToken()));
            if (resp.status() >= 200 && resp.status() < 300) {
                JsonNode data = MAPPER.readTree(resp.text()).path("data");
                if (data.isArray() && data.size() > 0) {
                    for (JsonNode c : data) {
                        String name = c.path("name").asText("").trim();
                        if (preferredCounter != null && name.equalsIgnoreCase(preferredCounter.trim())) {
                            flowContext.counterId = c.path("id").asText("");
                            flowContext.pharmacyId = c.path("mdmHisLocationId").asText(flowContext.counterId);
                            return name;
                        }
                    }
                    for (JsonNode c : data) {
                        String name = c.path("name").asText("").trim();
                        if (name.toUpperCase().contains("OP")) {
                            flowContext.counterId = c.path("id").asText("");
                            flowContext.pharmacyId = c.path("mdmHisLocationId").asText(flowContext.counterId);
                            return name;
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOG.debug("Live pharmacy counter discovery skipped: {}", e.getMessage());
        }
        return preferredCounter;
    }

    public static void assertZeroServerErrors(OpFlowNetworkInspector inspector) {
        if (inspector == null) {
            return;
        }
        List<OpFlowNetworkInspector.ApiExchange> fiveXx = inspector.getExchanges().stream()
                .filter(e -> e.status >= 500)
                .collect(Collectors.toList());
        if (!fiveXx.isEmpty()) {
            String details = fiveXx.stream()
                    .map(e -> e.method + " " + e.url + " -> HTTP " + e.status)
                    .collect(Collectors.joining(" | "));
            throw new IllegalStateException("Detected HTTP 5xx server failure(s): " + details);
        }
    }

    public static void assertFlowIntegrity(
            OpFlowContext flowContext,
            OpFlowNetworkInspector inspector,
            boolean requireSample,
            boolean requireRadiology) {
        assertZeroServerErrors(inspector);
        if (flowContext == null) {
            return;
        }
        if (!flowContext.patientRegistered || flowContext.mriNumber == null || flowContext.mriNumber.trim().isEmpty()) {
            throw new IllegalStateException("Flow integrity assertion failed: missing registered patient UHID/MRI.");
        }
        if (requireSample && (flowContext.sampleNumber == null || flowContext.sampleNumber.trim().isEmpty())) {
            throw new IllegalStateException("Flow integrity assertion failed: missing collected Lab sampleNumber.");
        }
        if (requireRadiology && !flowContext.radiologyReportReleased) {
            throw new IllegalStateException("Flow integrity assertion failed: Radiology report release was not confirmed.");
        }
    }
}
