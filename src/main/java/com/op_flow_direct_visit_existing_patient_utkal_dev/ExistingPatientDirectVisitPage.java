package com.op_flow_direct_visit_existing_patient_utkal_dev;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medvista.qa.opflow.OpFlowConfig;
import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.DirectVisitExistingPatientDataset;
import com.medvista.qa.opflow.OpFlowUiFallbacks;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.RequestOptions;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;
import com.op_flow_medication_orders_utkal_dev.PatientRegistrationPage;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Automates FDM -> Appointment List -> Direct Visit for an EXISTING patient (no Express Registration):
 * 1. Resolves an existing patient from configuration (-DdirectVisit.existingPatient / -Dpatient.uhid / JSON)
 *    or dynamically discovers a clean non-admitted OP existing patient via backend search + Direct Visit grid.
 * 2. Creates Direct Visit (Specialization: Cardiology -> Physician: Dr. Akash Doctor) and saves,
 *    handling "Already Exist For Same Patient" confirmation modals cleanly if present.
 * 3. Selects the patient's Direct Visit row -> Mark Arrive -> completes billing if Registration/Consultation fee
 *    is pending, or proceeds straight through checklist Mark Arrive if already registered.
 */
public class ExistingPatientDirectVisitPage {

    private static final Pattern UHID_PATTERN = Pattern.compile("\\b(202\\d{7})\\b");
    private static final Pattern NAME_SALUTATION_PATTERN = Pattern.compile(
            "(?:Mr\\.|Mrs\\.|Ms\\.|Dr\\.|Master|Baby)\\s+[A-Za-z0-9]+(?:\\s+[A-Za-z0-9]+)*",
            Pattern.CASE_INSENSITIVE);

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static final class ExistingPatientSelection {
        private final String uhid;
        private final PatientRegistrationPage.PatientData patientData;

        public ExistingPatientSelection(String uhid, PatientRegistrationPage.PatientData patientData) {
            this.uhid = uhid;
            this.patientData = patientData;
        }

        public String uhid() {
            return uhid;
        }

        public PatientRegistrationPage.PatientData patientData() {
            return patientData;
        }
    }

    public ExistingPatientSelection resolveExistingPatient(
            Page page,
            DirectVisitExistingPatientDataset dataset,
            OpFlowContext flowContext) {
        DirectVisitExistingPatientDataset cfg = dataset != null
                ? dataset
                : OpFlowDatasets.getActiveDataset().directVisitExistingPatient();

        openDirectVisitForm(page);
        Locator searchPat = page.locator("input[placeholder='Search Patient']").first();
        searchPat.waitFor(new Locator.WaitForOptions().setTimeout(15_000));

        String configuredUhid = cfg.existingPatientUhid() != null ? cfg.existingPatientUhid().trim() : "";
        Locator chosenRow = null;
        String resolvedUhid = "";
        String rowText = "";

        if (!configuredUhid.isEmpty()) {
            searchPat.click();
            searchPat.fill(configuredUhid);
            searchPat.press("Enter");
            Locator exactRow = page.locator("tbody tr")
                    .filter(new Locator.FilterOptions().setHasText(configuredUhid))
                    .first();
            exactRow.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
            chosenRow = exactRow;
            resolvedUhid = configuredUhid;
            rowText = exactRow.innerText().replaceAll("\\s+", " ").trim();
        } else {
            // Try clean Layer 3 discovery first so we skip active IP admissions / temp patients
            String apiPickedUhid = discoverCleanExistingOpPatientUhid(page, cfg, flowContext);
            if (apiPickedUhid != null && !apiPickedUhid.isBlank()) {
                searchPat.click();
                searchPat.fill(apiPickedUhid);
                searchPat.press("Enter");
                Locator apiRow = page.locator("tbody tr")
                        .filter(new Locator.FilterOptions().setHasText(apiPickedUhid))
                        .first();
                try {
                    apiRow.waitFor(new Locator.WaitForOptions().setTimeout(12_000));
                    chosenRow = apiRow;
                    resolvedUhid = apiPickedUhid;
                    rowText = apiRow.innerText().replaceAll("\\s+", " ").trim();
                } catch (TimeoutError ignored) {
                }
            }

            if (chosenRow == null) {
                List<String> queries = new ArrayList<>(cfg.existingPatientQueries());
                if (queries.isEmpty()) {
                    queries.add("2026");
                }
                for (String q : queries) {
                    if (q == null || q.isBlank()) {
                        continue;
                    }
                    searchPat.click();
                    searchPat.fill(q.trim());
                    searchPat.press("Enter");
                    Locator rows = page.locator("tbody tr");
                    try {
                        rows.first().waitFor(new Locator.WaitForOptions().setTimeout(6_000));
                    } catch (TimeoutError ignored) {
                        continue;
                    }
                    List<Integer> validIndices = new ArrayList<>();
                    int count = Math.min(rows.count(), 15);
                    for (int i = 0; i < count; i++) {
                        String t = rows.nth(i).innerText().replaceAll("\\s+", " ").trim();
                        if (UHID_PATTERN.matcher(t).find()
                                && !t.toLowerCase().contains("no record")
                                && !t.contains("ER_")) {
                            validIndices.add(i);
                        }
                    }
                    if (!validIndices.isEmpty()) {
                        int pickIdx = validIndices.get(ThreadLocalRandom.current().nextInt(validIndices.size()));
                        chosenRow = rows.nth(pickIdx);
                        rowText = chosenRow.innerText().replaceAll("\\s+", " ").trim();
                        Matcher m = UHID_PATTERN.matcher(rowText);
                        if (m.find()) {
                            resolvedUhid = m.group(1);
                            break;
                        }
                    }
                }
            }
        }

        if (chosenRow == null || resolvedUhid.isBlank()) {
            throw new IllegalStateException(
                    "Could not resolve any existing patient on Direct Visit Search Patient screen.");
        }

        PatientRegistrationPage.PatientData patientData = parsePatientRow(rowText);
        if (flowContext != null) {
            flowContext.recordPatient(resolvedUhid, flowContext.patientId);
            flowContext.patientFirstName = patientData.firstName;
            flowContext.patientFullName = (patientData.firstName + " " + patientData.lastName).trim();
        }
        System.out.println("      Selected Existing Patient UHID: " + resolvedUhid + " | Row: " + rowText);
        return new ExistingPatientSelection(resolvedUhid, patientData);
    }

    public String createDirectVisitAndMarkArrive(
            Page page,
            String uhid,
            DirectVisitExistingPatientDataset dataset,
            OpFlowContext flowContext) {
        DirectVisitExistingPatientDataset cfg = dataset != null
                ? dataset
                : OpFlowDatasets.getActiveDataset().directVisitExistingPatient();
        int maxAttempts = Math.max(1, cfg.maxRegistrationFeeAttempts());

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            System.out.println("      [Direct Visit - Existing Patient] Attempt " + attempt + "/"
                    + maxAttempts + " for UHID: " + uhid);
            if (flowContext == null || !flowContext.appointmentBooked) {
                submitDirectVisitForm(page, uhid, cfg);
                if (flowContext != null) {
                    flowContext.appointmentBooked = true;
                }
            }

            boolean arrived = attemptMarkArrive(page, uhid, cfg.requireRegistrationFee());
            if (arrived) {
                String summary = cfg.doctorFullName() + " (" + cfg.specialization()
                        + ") | Direct Visit (Existing Patient) | Arrived";
                if (flowContext != null) {
                    flowContext.appointmentBooked = true;
                    flowContext.consultationPaid = true;
                    flowContext.patientArrived = true;
                    flowContext.appointmentDetails = summary;
                }
                return summary;
            }

            System.out.println("      [Direct Visit - Existing Patient] Mark Arrive condition not satisfied on attempt "
                    + attempt + "; retrying...");
            AuthHelper.closePopupTabs(page);
            AuthHelper.dismissModalOverlay(page);
        }

        throw new IllegalStateException("Could not complete Direct Visit & Mark Arrive for existing patient UHID "
                + uhid + " after " + maxAttempts + " attempts.");
    }

    private void submitDirectVisitForm(Page page, String uhid, DirectVisitExistingPatientDataset cfg) {
        if (!page.url().contains("direct-visit")) {
            openDirectVisitForm(page);
        }

        // Search & select existing patient via radio button
        Locator searchPat = page.locator("input[placeholder='Search Patient']").first();
        searchPat.waitFor();
        searchPat.click();
        searchPat.fill(uhid);
        searchPat.press("Enter");

        Locator patRow = page.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(uhid)).first();
        patRow.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        patRow.locator(".p-radiobutton-box, p-radiobutton").first().click();
        page.waitForTimeout(600);

        // Select Specialization (Cardiology) & Physician (Dr. Akash Doctor)
        page.locator("#SelectDoctors").click();
        Locator docDialog = page.locator(".p-dialog, [role='dialog']").last();
        docDialog.waitFor(new Locator.WaitForOptions().setTimeout(15_000));

        Locator specDrop = docDialog.locator("p-dropdown").first();
        OpFlowUiFallbacks.selectDropdownWithFallback(page, specDrop, cfg.specialization(), "Specialization");
        page.waitForTimeout(400);

        Locator phySearch = docDialog.locator("input").first();
        phySearch.click();
        phySearch.fill(cfg.doctorSearch());
        docDialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Search")).click();

        String docRegex = cfg.doctorSearch().replaceAll("[^a-zA-Z0-9 .]", "");
        Locator docRow = docDialog.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile(docRegex, Pattern.CASE_INSENSITIVE)))
                .first();
        try {
            docRow.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        } catch (TimeoutError e) {
            docRow = docDialog.locator("tbody tr").first();
            docRow.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
        }
        docRow.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Select")).click();
        page.waitForTimeout(1_000);

        // Select mandatory dropdowns: Payer Type & Conduct Mode
        Map<String, String> wantedDropdowns = new LinkedHashMap<>();
        wantedDropdowns.put("payerType", cfg.payerType());
        wantedDropdowns.put("appointmentType", cfg.conductMode());

        for (Map.Entry<String, String> e : wantedDropdowns.entrySet()) {
            Locator d = page.locator("p-dropdown[formcontrolname='" + e.getKey() + "']");
            OpFlowUiFallbacks.selectDropdownWithFallback(page, d, e.getValue(), e.getKey());
            page.waitForTimeout(250);
        }

        // Visit Type: MedVista auto-evaluates Follow-up rules (/ipd/followup/rule/get/visit/type)
        // Only change visitType if unselected or if preferred Visit Type (excluding Referral Visit fallback) exists.
        Locator visitDrop = page.locator("p-dropdown[formcontrolname='visitType']").first();
        if (visitDrop.count() > 0 && visitDrop.isVisible()) {
            String currentVisit = visitDrop.innerText().replaceAll("\\s+", " ").trim();
            if (currentVisit.isEmpty() || currentVisit.equalsIgnoreCase("Select")
                    || currentVisit.toLowerCase().contains("select visit")) {
                OpFlowUiFallbacks.selectDropdownWithFallback(page, visitDrop, cfg.visitType(), "visitType");
                page.waitForTimeout(250);
            } else {
                System.out.println("      Visit Type auto-selected by rule: " + currentVisit);
            }
        }

        Locator saveBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("^Save$", Pattern.CASE_INSENSITIVE))).first();
        saveBtn.click();

        // Handle optional "Admission / Appointment Already Exist For Same Patient" confirmation modal
        Locator alreadyExistYes = page.locator(".p-dialog, [role='dialog']")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Already Exist For Same Patient", Pattern.CASE_INSENSITIVE)))
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("^Yes$", Pattern.CASE_INSENSITIVE)))
                .first();
        try {
            alreadyExistYes.waitFor(new Locator.WaitForOptions().setTimeout(3_000));
            if (alreadyExistYes.isVisible()) {
                System.out.println("      Existing admission/appointment confirmation modal shown; confirming Yes...");
                OpFlowUiFallbacks.clickAndWaitForApi(page, alreadyExistYes, "/direct/visit", 20_000);
            }
        } catch (TimeoutError ignored) {
        }

        page.waitForURL(u -> u.contains("/appointment/all-appointment") && !u.contains("direct-visit"),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_000);
        System.out.println("      Saved Direct Visit for existing patient UHID: " + uhid + " (" + cfg.doctorFullName() + ")");
    }

    private boolean attemptMarkArrive(Page page, String uhid, boolean requireRegFee) {
        if (!page.url().contains("/appointment/all-appointment") || page.url().contains("direct-visit")) {
            openAppointmentList(page);
        }

        String todayDdMmYyyy = LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        Locator patApptTodayNotArrived = page.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(uhid))
                .filter(new Locator.FilterOptions().setHasText(todayDdMmYyyy))
                .filter(new Locator.FilterOptions().setHasNotText(Pattern.compile("\\bArrived\\b", Pattern.CASE_INSENSITIVE)))
                .first();
        Locator patApptFallback = page.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(uhid)).first();

        Locator targetAppt;
        try {
            patApptTodayNotArrived.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
            targetAppt = patApptTodayNotArrived;
        } catch (TimeoutError ignored) {
            patApptFallback.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
            targetAppt = patApptFallback;
        }
        targetAppt.scrollIntoViewIfNeeded();
        Locator safeCell = targetAppt.getByText(
                Pattern.compile("Cardiology|Consultation|Follow-up|First Visit|Open", Pattern.CASE_INSENSITIVE))
                .first();
        if (safeCell.count() > 0 && safeCell.isVisible()) {
            safeCell.click();
        } else {
            targetAppt.locator("td").last().click();
        }
        page.waitForTimeout(800);

        Locator markArriveBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("^Mark Arrive$", Pattern.CASE_INSENSITIVE)))
                .first();
        markArriveBtn.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        markArriveBtn.click();

        Locator pendingBillingBtn = page.getByRole(AriaRole.ROW,
                new Page.GetByRoleOptions().setName(Pattern.compile("Billing\\*.*PENDING", Pattern.CASE_INSENSITIVE)))
                .getByRole(AriaRole.BUTTON)
                .first();
        Locator checklistArriveBtn = page.locator(".p-dialog, [role='dialog']")
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("^Mark Arrive$", Pattern.CASE_INSENSITIVE)))
                .first();

        pendingBillingBtn.or(checklistArriveBtn).first().waitFor(new Locator.WaitForOptions().setTimeout(15_000));

        if (pendingBillingBtn.isVisible()) {
            pendingBillingBtn.click();
            Locator billingDialog = page.locator(".p-dialog, [role='dialog']")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Sales Orders|Patient Details", Pattern.CASE_INSENSITIVE)))
                    .last();
            Locator commitBtn = billingDialog.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(Pattern.compile("Commit & Print", Pattern.CASE_INSENSITIVE)))
                    .first();
            Locator chargeRow = billingDialog.locator("tbody tr")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("REGISTRATION|CONSULTATION|CHARGE|FEE", Pattern.CASE_INSENSITIVE)))
                    .first();
            boolean hasCharge = false;
            try {
                chargeRow.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
                commitBtn.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                page.waitForTimeout(1_200);
                hasCharge = chargeRow.isVisible() && commitBtn.isVisible();
            } catch (TimeoutError ignored) {
            }

            if (hasCharge) {
                String chargeText = chargeRow.innerText().replaceAll("\\s+", " ").trim();
                System.out.println("      Visit/Reg charge displayed: " + chargeText);

                // For follow-up / existing patient billing (e.g. ₹0.00 Free Follow-up), click Plus (+) to add payment line before Commit & Print
                Locator plusBtn = billingDialog.locator("button:has(.pi-plus), button:has-text('+')").first();
                if (plusBtn.count() > 0 && plusBtn.isVisible() && !plusBtn.isDisabled()) {
                    plusBtn.scrollIntoViewIfNeeded();
                    plusBtn.click();
                    page.waitForTimeout(800);
                    System.out.println("      Clicked Plus (+) icon to add payment entry before Commit & Print.");
                }

                commitBtn.scrollIntoViewIfNeeded();
                commitBtn.click();

                Locator yesBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes")).first();
                try {
                    yesBtn.waitFor(new Locator.WaitForOptions().setTimeout(6_000));
                } catch (TimeoutError retryClick) {
                    if (commitBtn.isVisible() && !commitBtn.isDisabled()) {
                        page.waitForTimeout(800);
                        commitBtn.click();
                    }
                    yesBtn.waitFor(new Locator.WaitForOptions().setTimeout(12_000));
                }
                OpFlowUiFallbacks.clickAndWaitForApi(page, yesBtn, "/confirm/payment", 15_000);
                page.waitForTimeout(1_000);
                AuthHelper.closePopupTabs(page);
                page.bringToFront();
                page.waitForTimeout(800);
            } else {
                if (requireRegFee) {
                    return false;
                }
                System.out.println("      No pending Registration/Visit fee charge for existing patient UHID "
                        + uhid + "; proceeding to complete Mark Arrive...");
                openAppointmentList(page);
                targetAppt = page.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(uhid)).first();
                targetAppt.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
                targetAppt.scrollIntoViewIfNeeded();
                targetAppt.click();
                page.waitForTimeout(600);
                markArriveBtn.click();
            }
        } else {
            System.out.println("      Existing patient Billing* already satisfied; proceeding directly with Mark Arrive checklist...");
        }

        checklistArriveBtn.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        OpFlowUiFallbacks.clickAndWaitForApi(page, checklistArriveBtn, "/mark/arrive", 15_000);
        page.waitForTimeout(1_000);

        AuthHelper.closePopupTabs(page);
        AuthHelper.dismissModalOverlay(page);
        System.out.println("      Direct Visit Marked Arrived for existing patient UHID: " + uhid);
        return true;
    }

    private String discoverCleanExistingOpPatientUhid(
            Page page,
            DirectVisitExistingPatientDataset cfg,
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
                for (JsonNode p : candidates) {
                    String pid = p.path("id").asText("");
                    String mpi = p.path("mpi").asText("");
                    if (!hasActiveAdmissionOrTodayAppt(page, origin, token, pid)) {
                        flowContext.patientId = pid;
                        return mpi;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private boolean hasActiveAdmissionOrTodayAppt(Page page, String origin, String token, String patientId) {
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
            APIResponse apptResp = page.context().request().get(
                    origin + "/appointment/existing/patient/appointment?Date=" + System.currentTimeMillis()
                            + "&participantId=&siteId=2&patientId=" + patientId,
                    RequestOptions.create().setHeader("Authorization", "Bearer " + token));
            if (apptResp.status() >= 200 && apptResp.status() < 300) {
                JsonNode root = MAPPER.readTree(apptResp.text());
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

    private void openDirectVisitForm(Page page) {
        openAppointmentList(page);
        Locator dvBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("Direct Visit", Pattern.CASE_INSENSITIVE))).first();
        dvBtn.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        dvBtn.click();
        page.waitForURL(u -> u.contains("direct-visit"), new Page.WaitForURLOptions().setTimeout(20_000));
        page.waitForTimeout(1_000);
    }

    private void openAppointmentList(Page page) {
        if (!page.url().contains("/front-desk-management")) {
            AuthHelper.openModuleFromHome(page, "Front Desk Management");
            page.waitForTimeout(1_200);
        }
        Locator sidebar = page.locator("app-sidebar").first();
        if (sidebar.count() > 0 && sidebar.isVisible()) {
            sidebar.hover();
            page.waitForTimeout(300);
        }
        Locator apptListLink = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Appointment List")).first();
        if (!apptListLink.isVisible()) {
            Locator apptMenu = page.locator("app-sidebar a")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Appointment\\s*$", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (apptMenu.count() > 0 && apptMenu.isVisible()) {
                apptMenu.scrollIntoViewIfNeeded();
                apptMenu.click();
                page.waitForTimeout(400);
            }
        }
        if (apptListLink.count() > 0) {
            apptListLink.scrollIntoViewIfNeeded();
            apptListLink.click(new Locator.ClickOptions().setForce(true));
        }
        try {
            page.waitForURL(u -> u.contains("/appointment/all-appointment") && !u.contains("direct-visit"),
                    new Page.WaitForURLOptions().setTimeout(4_000));
        } catch (TimeoutError ignored) {
            page.evaluate("() => window.location.hash = '#/front-desk-management/appointment/all-appointment'");
            page.waitForURL(u -> u.contains("/appointment/all-appointment"), new Page.WaitForURLOptions().setTimeout(10_000));
        }
        page.mouse().move(900, 120);
        page.waitForTimeout(1_200);
    }

    private static PatientRegistrationPage.PatientData parsePatientRow(String rowText) {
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
        return new PatientRegistrationPage.PatientData(title, firstName, lastName, "35", "9200000000", gender,
                "existing.patient@medvista-qa.example.test");
    }
}
