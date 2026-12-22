package com.medvista.qa.api.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Synthetic or registered patient demographics and core identifiers.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class PatientRecord {

    private Long corePatientId;
    private String mpi;
    private String salutation = "Mr";
    private String firstName;
    private String middleName = "";
    private String lastName;
    private String fullName;
    private String gender = "M";
    private int age = 30;
    private String dobDisplay;
    private long dobEpochMs;
    private String mobile;
    private String nationality = "Indian";

    public Long getCorePatientId() {
        return corePatientId;
    }

    public void setCorePatientId(Long corePatientId) {
        this.corePatientId = corePatientId;
    }

    public String getMpi() {
        return mpi;
    }

    public void setMpi(String mpi) {
        this.mpi = mpi;
    }

    public String getSalutation() {
        return salutation;
    }

    public void setSalutation(String salutation) {
        this.salutation = salutation;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getMiddleName() {
        return middleName;
    }

    public void setMiddleName(String middleName) {
        this.middleName = middleName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public int getAge() {
        return age;
    }

    public void setAge(int age) {
        this.age = age;
    }

    public String getDobDisplay() {
        return dobDisplay;
    }

    public void setDobDisplay(String dobDisplay) {
        this.dobDisplay = dobDisplay;
    }

    public long getDobEpochMs() {
        return dobEpochMs;
    }

    public void setDobEpochMs(long dobEpochMs) {
        this.dobEpochMs = dobEpochMs;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getNationality() {
        return nationality;
    }

    public void setNationality(String nationality) {
        this.nationality = nationality;
    }
}
