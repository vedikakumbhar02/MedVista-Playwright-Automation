package com.medvista.qa.api.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Ward, room, and bed selection metadata for IP admission and post-discharge bed release.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class BedInfo {

    private Long bedId;
    private Long bedLocationId;
    private String bedCode;
    private String bedName;
    private Long roomId;
    private String roomCode;
    private String roomName;
    private Long wardId;
    private String wardCode;
    private String wardName;
    private Long bedCategoryId;
    private String bedCategoryIdentifier;
    private String bedCategoryName;
    private String status;

    public Long getBedId() {
        return bedId;
    }

    public void setBedId(Long bedId) {
        this.bedId = bedId;
    }

    public Long getBedLocationId() {
        return bedLocationId;
    }

    public void setBedLocationId(Long bedLocationId) {
        this.bedLocationId = bedLocationId;
    }

    public String getBedCode() {
        return bedCode;
    }

    public void setBedCode(String bedCode) {
        this.bedCode = bedCode;
    }

    public String getBedName() {
        return bedName;
    }

    public void setBedName(String bedName) {
        this.bedName = bedName;
    }

    public Long getRoomId() {
        return roomId;
    }

    public void setRoomId(Long roomId) {
        this.roomId = roomId;
    }

    public String getRoomCode() {
        return roomCode;
    }

    public void setRoomCode(String roomCode) {
        this.roomCode = roomCode;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    public Long getWardId() {
        return wardId;
    }

    public void setWardId(Long wardId) {
        this.wardId = wardId;
    }

    public String getWardCode() {
        return wardCode;
    }

    public void setWardCode(String wardCode) {
        this.wardCode = wardCode;
    }

    public String getWardName() {
        return wardName;
    }

    public void setWardName(String wardName) {
        this.wardName = wardName;
    }

    public Long getBedCategoryId() {
        return bedCategoryId;
    }

    public void setBedCategoryId(Long bedCategoryId) {
        this.bedCategoryId = bedCategoryId;
    }

    public String getBedCategoryIdentifier() {
        return bedCategoryIdentifier;
    }

    public void setBedCategoryIdentifier(String bedCategoryIdentifier) {
        this.bedCategoryIdentifier = bedCategoryIdentifier;
    }

    public String getBedCategoryName() {
        return bedCategoryName;
    }

    public void setBedCategoryName(String bedCategoryName) {
        this.bedCategoryName = bedCategoryName;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
