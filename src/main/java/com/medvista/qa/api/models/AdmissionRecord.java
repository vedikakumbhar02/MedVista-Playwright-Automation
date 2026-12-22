package com.medvista.qa.api.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Core identifiers generated when a patient is admitted to IPD.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class AdmissionRecord {

    private Long admissionId;
    private String encounterId;
    private String displayAdmissionNumber;
    private String status;
    private String admittingPhysician;
    private Long admittingPhysicianId;
    private String careSetting;
    private String department;
    private String specialityIdentifier;
    private String payerType;

    public Long getAdmissionId() {
        return admissionId;
    }

    public void setAdmissionId(Long admissionId) {
        this.admissionId = admissionId;
    }

    public String getEncounterId() {
        return encounterId;
    }

    public void setEncounterId(String encounterId) {
        this.encounterId = encounterId;
    }

    public String getDisplayAdmissionNumber() {
        return displayAdmissionNumber;
    }

    public void setDisplayAdmissionNumber(String displayAdmissionNumber) {
        this.displayAdmissionNumber = displayAdmissionNumber;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getAdmittingPhysician() {
        return admittingPhysician;
    }

    public void setAdmittingPhysician(String admittingPhysician) {
        this.admittingPhysician = admittingPhysician;
    }

    public Long getAdmittingPhysicianId() {
        return admittingPhysicianId;
    }

    public void setAdmittingPhysicianId(Long admittingPhysicianId) {
        this.admittingPhysicianId = admittingPhysicianId;
    }

    public String getCareSetting() {
        return careSetting;
    }

    public void setCareSetting(String careSetting) {
        this.careSetting = careSetting;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getSpecialityIdentifier() {
        return specialityIdentifier;
    }

    public void setSpecialityIdentifier(String specialityIdentifier) {
        this.specialityIdentifier = specialityIdentifier;
    }

    public String getPayerType() {
        return payerType;
    }

    public void setPayerType(String payerType) {
        this.payerType = payerType;
    }
}
