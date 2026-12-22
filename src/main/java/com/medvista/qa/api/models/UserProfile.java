package com.medvista.qa.api.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Collections;
import java.util.List;

/**
 * User identity and role metadata from GET /ums/user/profile/{username}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserProfile {

    private String username;
    private long coreUserId;
    private String fullDisplayName;
    private long defaultSiteId;
    private long customerBusinessId;
    private List<String> roleNames = Collections.emptyList();
    private List<String> roleCodes = Collections.emptyList();

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public long getCoreUserId() {
        return coreUserId;
    }

    public void setCoreUserId(long coreUserId) {
        this.coreUserId = coreUserId;
    }

    public String getFullDisplayName() {
        return fullDisplayName;
    }

    public void setFullDisplayName(String fullDisplayName) {
        this.fullDisplayName = fullDisplayName;
    }

    public long getDefaultSiteId() {
        return defaultSiteId;
    }

    public void setDefaultSiteId(long defaultSiteId) {
        this.defaultSiteId = defaultSiteId;
    }

    public long getCustomerBusinessId() {
        return customerBusinessId;
    }

    public void setCustomerBusinessId(long customerBusinessId) {
        this.customerBusinessId = customerBusinessId;
    }

    public List<String> getRoleNames() {
        return roleNames;
    }

    public void setRoleNames(List<String> roleNames) {
        this.roleNames = roleNames;
    }

    public List<String> getRoleCodes() {
        return roleCodes;
    }

    public void setRoleCodes(List<String> roleCodes) {
        this.roleCodes = roleCodes;
    }
}
