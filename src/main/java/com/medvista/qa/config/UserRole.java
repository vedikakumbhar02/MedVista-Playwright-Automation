package com.medvista.qa.config;

/**
 * Logical application roles across the MedVista HIS IP Admission-to-Discharge workflow.
 * Each role maps to dedicated environment variable keys so credentials are never hardcoded.
 */
public enum UserRole {
    ADMIN("Admin", "MEDVISTA_ADMIN_USER", "MEDVISTA_ADMIN_PASS"),
    DOCTOR("Doctor", "MEDVISTA_DOCTOR_USER", "MEDVISTA_DOCTOR_PASS"),
    NURSE("Nurse", "MEDVISTA_NURSE_USER", "MEDVISTA_NURSE_PASS"),
    FRONTDESK("Front Desk", "MEDVISTA_FRONTDESK_USER", "MEDVISTA_FRONTDESK_PASS"),
    BILLING("Billing", "MEDVISTA_BILLING_USER", "MEDVISTA_BILLING_PASS"),
    PHARMACY("Pharmacy", "MEDVISTA_PHARMACY_USER", "MEDVISTA_PHARMACY_PASS"),
    LAB_TECH("Lab Technician", "MEDVISTA_LAB_USER", "MEDVISTA_LAB_PASS");

    private final String displayName;
    private final String usernameEnvKey;
    private final String passwordEnvKey;

    UserRole(String displayName, String usernameEnvKey, String passwordEnvKey) {
        this.displayName = displayName;
        this.usernameEnvKey = usernameEnvKey;
        this.passwordEnvKey = passwordEnvKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getUsernameEnvKey() {
        return usernameEnvKey;
    }

    public String getPasswordEnvKey() {
        return passwordEnvKey;
    }
}
