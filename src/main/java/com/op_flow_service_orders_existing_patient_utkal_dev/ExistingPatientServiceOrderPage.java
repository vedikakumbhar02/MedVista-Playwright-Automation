package com.op_flow_service_orders_existing_patient_utkal_dev;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medvista.qa.opflow.OpFlowConfig;
import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.ServiceOrdersExistingPatientDataset;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.RequestOptions;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;
import com.op_flow_medication_orders_utkal_dev.PatientRegistrationPage.PatientData;
import com.op_flow_service_orders_utkal_dev.NewServiceOrderPage;
import com.op_flow_service_orders_utkal_dev.NewServiceOrderPage.OrderedServicePair;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automates FDM -> Billing -> New Service Order for an EXISTING patient (no new Add New patient registration):
 * 1. Resolves an existing patient from configuration (-Dservice.existingPatient / -Dpatient.uhid / JSON)
 *    or dynamically discovers a clean non-admitted OP existing patient via /core/patient/list/2 + UI search.
 * 2. Searches the UHID inside New Service Order (#mpi -> #search), clicks the matching row, and opens ordering.
 * 3. Delegates Physician selection, Lab + Radiology item addition, and Commit & Print billing to NewServiceOrderPage.
 */
public class ExistingPatientServiceOrderPage {

    private static final Pattern UHID_PATTERN = Pattern.compile("\\b(202\\d{7})\\b");
    private static final Pattern NAME_SALUTATION_PATTERN = Pattern.compile(
            "(?:Mr\\.|Mrs\\.|Ms\\.|Dr\\.|Master|Baby)\\s+[A-Za-z0-9]+(?:\\s+[A-Za-z0-9]+)*",
            Pattern.CASE_INSENSITIVE);

    private final NewServiceOrderPage delegate = new NewServiceOrderPage();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static final class ExistingServicePatient {
        private final String uhid;
        private final PatientData patientData;

        public ExistingServicePatient(String uhid, PatientData patientData) {
            this.uhid = uhid;
            this.patientData = patientData;
        }

        public String uhid() {
            return uhid;
        }

        public PatientData patientData() {
            return patientData;
        }
    }

    public ExistingServicePatient resolveAndSelectExistingPatient(
            Page page,
            ServiceOrdersExistingPatientDataset dataset,
            OpFlowContext flowContext) {
        ServiceOrdersExistingPatientDataset cfg = dataset != null
                ? dataset
                : OpFlowDatasets.getActiveDataset().serviceOrdersExistingPatient();

        openNewServiceOrderSearchPage(page);

        String configuredUhid = cfg.existingPatientUhid() != null ? cfg.existingPatientUhid().trim() : "";
        String resolvedUhid = configuredUhid;
        if (resolvedUhid.isEmpty()) {
            resolvedUhid = discoverCleanExistingOpPatientUhid(page, cfg, flowContext);
        }

        Locator row = null;
        String rowText = "";

        if (resolvedUhid != null && !resolvedUhid.isBlank()) {
            Locator mpi = page.locator("#mpi").first();
            mpi.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
            mpi.fill(resolvedUhid);
            page.locator("button#search").first().click();

            Locator match = page.locator("tbody tr")
                    .filter(new Locator.FilterOptions().setHasText(resolvedUhid))
                    .first();
            try {
                match.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
                row = match;
                rowText = match.innerText().replaceAll("\\s+", " ").trim();
            } catch (TimeoutError ignored) {
                resolvedUhid = "";
            }
        }

        if (row == null) {
            Locator nameInput = page.locator("#firstName, input[placeholder*='Name' i]").first();
            for (String q : cfg.existingPatientQueries()) {
                if (q == null || q.isBlank()) {
                    continue;
                }
                if (q.matches("\\d+")) {
                    Locator mpi = page.locator("#mpi").first();
                    mpi.fill(q.trim());
                } else if (nameInput.count() > 0 && nameInput.isVisible()) {
                    page.locator("#mpi").first().fill("");
                    nameInput.fill(q.trim());
                }
                page.locator("button#search").first().click();
                Locator rows = page.locator("tbody tr");
                try {
                    rows.first().waitFor(new Locator.WaitForOptions().setTimeout(6_000));
                } catch (TimeoutError ignored) {
                    continue;
                }
                int count = Math.min(rows.count(), 15);
                for (int i = 0; i < count; i++) {
                    String txt = rows.nth(i).innerText().replaceAll("\\s+", " ").trim();
                    Matcher m = UHID_PATTERN.matcher(txt);
                    if (m.find() && !txt.contains("ER_") && !txt.toLowerCase().contains("no record")) {
                        row = rows.nth(i);
                        rowText = txt;
                        resolvedUhid = m.group(1);
                        break;
                    }
                }
                if (row != null) {
                    break;
                }
            }
        }

        if (row == null || resolvedUhid == null || resolvedUhid.isBlank()) {
            throw new IllegalStateException(
                    "Could not resolve any existing patient on FDM -> Billing -> New Service Order.");
        }

        PatientData patientData = parsePatientRow(rowText);
        if (flowContext != null) {
            flowContext.recordPatient(resolvedUhid, flowContext.patientId);
            flowContext.patientFirstName = patientData.firstName;
            flowContext.patientFullName = (patientData.firstName + " " + patientData.lastName).trim();
        }

        row.click();
        page.waitForURL(u -> u.contains("/new-service-order/ordering/service-orders"),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_200);
        System.out.println("      Selected Existing Patient in New Service Order: " + resolvedUhid + " | Row: " + rowText);
        return new ExistingServicePatient(resolvedUhid, patientData);
    }

    public OrderedServicePair createBillAndCommitLabAndRadiology(
            Page page,
            String uhid,
            ServiceOrdersExistingPatientDataset dataset,
            OpFlowContext flowContext) {
        ServiceOrdersExistingPatientDataset cfg = dataset != null
                ? dataset
                : OpFlowDatasets.getActiveDataset().serviceOrdersExistingPatient();
        return delegate.createBillAndCommitLabAndRadiology(page, uhid, cfg.toServiceOrdersDataset(), flowContext);
    }

    private void openNewServiceOrderSearchPage(Page page) {
        if (!page.url().contains("/front-desk-management")) {
            AuthHelper.openModuleFromHome(page, "Front Desk Management");
            page.waitForTimeout(1_200);
        }
        Locator sidebar = page.locator("app-sidebar").first();
        if (sidebar.count() > 0 && sidebar.isVisible()) {
            sidebar.hover();
            page.waitForTimeout(400);
        }
        Locator billingMenu = page.locator("app-sidebar a")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Billing\\s*$", Pattern.CASE_INSENSITIVE)))
                .first();
        Locator newServiceLink = page.locator("a[href='#/front-desk-management/billing/new-service-order/search-register-patient']").first();
        if (!newServiceLink.isVisible() && billingMenu.count() > 0 && billingMenu.isVisible()) {
            billingMenu.scrollIntoViewIfNeeded();
            billingMenu.click();
            page.waitForTimeout(500);
        }
        newServiceLink.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        newServiceLink.scrollIntoViewIfNeeded();
        newServiceLink.click(new Locator.ClickOptions().setForce(true));
        try {
            page.waitForURL(u -> u.contains("/new-service-order/search-register-patient"),
                    new Page.WaitForURLOptions().setTimeout(4_000));
        } catch (TimeoutError ignored) {
            page.evaluate("() => window.location.hash = '#/front-desk-management/billing/new-service-order/search-register-patient'");
        }
        page.mouse().move(900, 120);
        page.waitForTimeout(1_200);
    }

    private String discoverCleanExistingOpPatientUhid(
            Page page,
            ServiceOrdersExistingPatientDataset cfg,
            OpFlowContext flowContext) {
        if (flowContext == null || flowContext.getAuthorizationToken() == null
                || flowContext.getAuthorizationToken().isBlank()) {
            return null;
        }
        try {
            String origin = resolveOrigin();
            String token = flowContext.getAuthorizationToken();
            for (String q : cfg.existingPatientQueries()) {
                if (q == null || q.isBlank()) {
                    continue;
                }
                String url = origin + "/core/patient/list/2?pageSize=15&pageNo=0&sortBy=id&nameMpiMobile="
                        + URLEncoder.encode(q.trim(), StandardCharsets.UTF_8)
                        + "&genderId=&dateOfBirth=&email=&mobileNumber=&externalMpi=&customerId=2";
                APIResponse resp = page.context().request().get(url,
                        RequestOptions.create().setHeader("Authorization", "Bearer " + token));
                if (resp.status() < 200 || resp.status() >= 300) {
                    continue;
                }
                JsonNode root = MAPPER.readTree(resp.text());
                JsonNode arr = root.path("data").path("patientdata");
                if (!arr.isArray()) {
                    continue;
                }
                List<JsonNode> candidates = new ArrayList<>();
                for (JsonNode p : arr) {
                    if (!p.isObject()) {
                        continue;
                    }
                    String mpi = p.path("mpi").asText("");
                    String name = p.path("patientName").asText("");
                    boolean deceased = p.path("isDeceased").asBoolean(false);
                    boolean temp = p.path("isTempPatient").asBoolean(false);
                    if (!deceased && !temp && UHID_PATTERN.matcher(mpi).matches() && !name.startsWith("ER_")) {
                        candidates.add(p);
                    }
                }
                Collections.shuffle(candidates);
                for (JsonNode p : candidates) {
                    String pid = p.path("id").asText("");
                    String mpi = p.path("mpi").asText("");
                    if (!hasActiveIpAdmission(page, origin, token, pid)) {
                        flowContext.patientId = pid;
                        return mpi;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private boolean hasActiveIpAdmission(Page page, String origin, String token, String patientId) {
        try {
            APIResponse admResp = page.context().request().get(
                    origin + "/ipd/existing/patient/admission?siteId=2&patientId=" + patientId,
                    RequestOptions.create().setHeader("Authorization", "Bearer " + token));
            if (admResp.status() >= 200 && admResp.status() < 300) {
                JsonNode root = MAPPER.readTree(admResp.text());
                if (root.path("data").isArray() && root.path("data").size() > 0) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static String resolveOrigin() {
        URI uri = URI.create(OpFlowConfig.getRequired("base.url"));
        int port = uri.getPort();
        return uri.getScheme() + "://" + uri.getHost() + (port > 0 ? ":" + port : "");
    }

    private static PatientData parsePatientRow(String rowText) {
        String title = "Mr.";
        String firstName = "Existing";
        String lastName = "Patient";
        String gender = "Male";

        Matcher m = NAME_SALUTATION_PATTERN.matcher(rowText);
        if (m.find()) {
            String[] parts = m.group().trim().split("\\s+");
            if (parts.length >= 2) {
                title = parts[0];
                firstName = parts[1];
                lastName = parts.length >= 3 ? parts[2] : "";
            }
        }
        if (rowText.toLowerCase().contains("female") || title.equalsIgnoreCase("Mrs.") || title.equalsIgnoreCase("Ms.")) {
            gender = "Female";
        }
        return new PatientData(title, firstName, lastName, "35", "9200000000", gender,
                "existing.patient@medvista-qa.example.test");
    }
}
