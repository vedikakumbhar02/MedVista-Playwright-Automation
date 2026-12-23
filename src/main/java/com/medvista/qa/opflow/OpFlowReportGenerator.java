package com.medvista.qa.opflow;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lightweight Java 11 OP Flow step/summary reporter writing timestamped HTML reports
 * into target/opflow-reports (gitignored) without external ExtentReports dependencies.
 */
public class OpFlowReportGenerator {

    public static final class StepEntry {
        public final String name;
        public final String status;
        public final long durationMs;
        public final String details;

        public StepEntry(String name, String status, long durationMs, String details) {
            this.name = name;
            this.status = status;
            this.durationMs = durationMs;
            this.details = details == null ? "" : details;
        }
    }

    private String suiteTitle = "OP Flow";
    private String environmentUrl = "";
    private String patientUhid = "";
    private String appointmentDetails = "";
    private String pharmacyShiftDetails = "";
    private String billingStatus = "";
    private String apiSummary = "";
    private String failureReason = "";
    private final List<String> orders = new ArrayList<String>();
    private final List<StepEntry> steps = new ArrayList<StepEntry>();
    private OpFlowContext flowContext;
    private final LocalDateTime startedAt = LocalDateTime.now();

    public void setSuiteTitle(String suiteTitle) { this.suiteTitle = suiteTitle; }
    public void setEnvironmentUrl(String environmentUrl) { this.environmentUrl = environmentUrl; }
    public void setPatientUhid(String patientUhid) { this.patientUhid = patientUhid; }
    public void setAppointmentDetails(String appointmentDetails) { this.appointmentDetails = appointmentDetails; }
    public void setPharmacyShiftDetails(String pharmacyShiftDetails) { this.pharmacyShiftDetails = pharmacyShiftDetails; }
    public void setBillingStatus(String billingStatus) { this.billingStatus = billingStatus; }
    public void setApiSummary(String apiSummary) { this.apiSummary = apiSummary; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public void setFailure(String errorMessage, String screenshotPath) {
        this.failureReason = (errorMessage == null ? "" : errorMessage)
                + (screenshotPath != null && !screenshotPath.isEmpty() ? " | Screenshot: " + screenshotPath : "");
    }
    public void setFlowContext(OpFlowContext flowContext) { this.flowContext = flowContext; }
    public void addOrder(String order) { if (order != null && !order.isEmpty()) orders.add(order); }
    public void addStep(String name, String status, long durationMs, String details) {
        steps.add(new StepEntry(name, status, durationMs, details));
    }

    public List<StepEntry> getSteps() {
        return Collections.unmodifiableList(steps);
    }

    public Path writeHtmlReport() {
        try {
            String dirCfg = OpFlowConfig.get("reports.dir");
            Path outDir = Paths.get(dirCfg.isEmpty() ? "target/opflow-reports" : dirCfg);
            Files.createDirectories(outDir);
            String ts = startedAt.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path out = outDir.resolve("op-flow-report-" + ts + ".html");
            StringBuilder sb = new StringBuilder();
            sb.append("<!DOCTYPE html><html><head><meta charset='UTF-8'><title>")
              .append(esc(suiteTitle))
              .append("</title><style>body{font-family:Arial,sans-serif;margin:24px;color:#1f2937}table{border-collapse:collapse;width:100%;margin-top:16px}th,td{border:1px solid #d1d5db;padding:8px;text-align:left}th{background:#f3f4f6}.PASS{color:#065f46;font-weight:bold}.FAIL{color:#991b1b;font-weight:bold}</style></head><body>");
            sb.append("<h1>").append(esc(suiteTitle)).append("</h1>");
            sb.append("<p><strong>Environment:</strong> ").append(esc(environmentUrl))
              .append(" | <strong>UHID:</strong> ").append(esc(patientUhid))
              .append(" | <strong>Billing:</strong> ").append(esc(billingStatus))
              .append("</p>");
            if (!appointmentDetails.isEmpty()) {
                sb.append("<p><strong>Visit/Appointment:</strong> ").append(esc(appointmentDetails)).append("</p>");
            }
            if (!pharmacyShiftDetails.isEmpty()) {
                sb.append("<p><strong>Pharmacy Shift:</strong> ").append(esc(pharmacyShiftDetails)).append("</p>");
            }
            if (!orders.isEmpty()) {
                sb.append("<p><strong>Orders:</strong> ").append(esc(String.join(" | ", orders))).append("</p>");
            }
            if (!apiSummary.isEmpty()) {
                sb.append("<p><strong>API Summary:</strong> ").append(esc(apiSummary)).append("</p>");
            }
            if (!failureReason.isEmpty()) {
                sb.append("<p class='FAIL'><strong>Failure:</strong> ").append(esc(failureReason)).append("</p>");
            }
            sb.append("<table><thead><tr><th>Step</th><th>Status</th><th>Duration (ms)</th><th>Details</th></tr></thead><tbody>");
            for (StepEntry st : steps) {
                sb.append("<tr><td>").append(esc(st.name))
                  .append("</td><td class='").append(esc(st.status)).append("'>").append(esc(st.status))
                  .append("</td><td>").append(st.durationMs)
                  .append("</td><td>").append(esc(st.details)).append("</td></tr>");
            }
            sb.append("</tbody></table></body></html>");
            Files.write(out, sb.toString().getBytes(StandardCharsets.UTF_8));
            return out.toAbsolutePath();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
