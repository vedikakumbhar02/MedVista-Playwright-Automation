package com.medvista.qa.api.models;

/**
 * Shared state passed across stages of an IP Admission-to-Discharge scenario.
 */
public class IpJourneyState {

    private PatientRecord patient = new PatientRecord();
    private BedInfo bed = new BedInfo();
    private AdmissionRecord admission = new AdmissionRecord();
    private Long clinicalSessionId;
    private Long salesOrderId;
    private Long billingPatientId;
    private Long invoiceId;
    private String invoiceNumber;
    private boolean nursingAcknowledged;
    private boolean clinicalDischarged;
    private boolean financiallySettled;
    private boolean departmentCleared;
    private boolean finalDischarged;
    private boolean bedVacated;

    public PatientRecord getPatient() {
        return patient;
    }

    public void setPatient(PatientRecord patient) {
        this.patient = patient;
    }

    public BedInfo getBed() {
        return bed;
    }

    public void setBed(BedInfo bed) {
        this.bed = bed;
    }

    public AdmissionRecord getAdmission() {
        return admission;
    }

    public void setAdmission(AdmissionRecord admission) {
        this.admission = admission;
    }

    public Long getClinicalSessionId() {
        return clinicalSessionId;
    }

    public void setClinicalSessionId(Long clinicalSessionId) {
        this.clinicalSessionId = clinicalSessionId;
    }

    public Long getSalesOrderId() {
        return salesOrderId;
    }

    public void setSalesOrderId(Long salesOrderId) {
        this.salesOrderId = salesOrderId;
    }

    public Long getBillingPatientId() {
        return billingPatientId;
    }

    public void setBillingPatientId(Long billingPatientId) {
        this.billingPatientId = billingPatientId;
    }

    public Long getInvoiceId() {
        return invoiceId;
    }

    public void setInvoiceId(Long invoiceId) {
        this.invoiceId = invoiceId;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public void setInvoiceNumber(String invoiceNumber) {
        this.invoiceNumber = invoiceNumber;
    }

    public boolean isNursingAcknowledged() {
        return nursingAcknowledged;
    }

    public void setNursingAcknowledged(boolean nursingAcknowledged) {
        this.nursingAcknowledged = nursingAcknowledged;
    }

    public boolean isClinicalDischarged() {
        return clinicalDischarged;
    }

    public void setClinicalDischarged(boolean clinicalDischarged) {
        this.clinicalDischarged = clinicalDischarged;
    }

    public boolean isFinanciallySettled() {
        return financiallySettled;
    }

    public void setFinanciallySettled(boolean financiallySettled) {
        this.financiallySettled = financiallySettled;
    }

    public boolean isDepartmentCleared() {
        return departmentCleared;
    }

    public void setDepartmentCleared(boolean departmentCleared) {
        this.departmentCleared = departmentCleared;
    }

    public boolean isFinalDischarged() {
        return finalDischarged;
    }

    public void setFinalDischarged(boolean finalDischarged) {
        this.finalDischarged = finalDischarged;
    }

    public boolean isBedVacated() {
        return bedVacated;
    }

    public void setBedVacated(boolean bedVacated) {
        this.bedVacated = bedVacated;
    }
}
