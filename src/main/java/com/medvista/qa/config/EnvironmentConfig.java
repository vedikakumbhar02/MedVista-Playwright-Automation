package com.medvista.qa.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Collections;
import java.util.Map;

/**
 * Environment-specific configuration (URLs, tenant/site identifiers, route hashes, and API paths)
 * loaded from config/environments/&lt;env&gt;.yml.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class EnvironmentConfig {

    private String name;
    private String baseUrl;
    private String apiBaseUrl;
    private String siteName;
    private long siteId;
    private long customerId;
    private long customerBusinessId;
    private String defaultPayerType = "SP";
    private String defaultCareSetting = "IP";
    private String defaultDepartment = "General Medicine";
    private String defaultNationality = "Indian";
    private String defaultCountryCode = "+91";
    private boolean allowDestructiveTests = false;
    private Map<String, String> routes = Collections.emptyMap();
    private Map<String, String> endpoints = Collections.emptyMap();

    public String routeUrl(String routeKey) {
        String path = routes.get(routeKey);
        if (path == null) {
            throw new IllegalArgumentException("Unknown UI route key: " + routeKey);
        }
        return joinUrl(baseUrl, path);
    }

    public String endpointPath(String endpointKey) {
        String path = endpoints.get(endpointKey);
        if (path == null) {
            throw new IllegalArgumentException("Unknown API endpoint key: " + endpointKey);
        }
        return path;
    }

    public String endpointUrl(String endpointKey) {
        return joinUrl(apiBaseUrl, endpointPath(endpointKey));
    }

    private static String joinUrl(String base, String path) {
        String cleanBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String cleanPath = path.startsWith("/") ? path : "/" + path;
        return cleanBase + cleanPath;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiBaseUrl() {
        return apiBaseUrl;
    }

    public void setApiBaseUrl(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl;
    }

    public String getSiteName() {
        return siteName;
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
    }

    public long getSiteId() {
        return siteId;
    }

    public void setSiteId(long siteId) {
        this.siteId = siteId;
    }

    public long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(long customerId) {
        this.customerId = customerId;
    }

    public long getCustomerBusinessId() {
        return customerBusinessId;
    }

    public void setCustomerBusinessId(long customerBusinessId) {
        this.customerBusinessId = customerBusinessId;
    }

    public String getDefaultPayerType() {
        return defaultPayerType;
    }

    public void setDefaultPayerType(String defaultPayerType) {
        this.defaultPayerType = defaultPayerType;
    }

    public String getDefaultCareSetting() {
        return defaultCareSetting;
    }

    public void setDefaultCareSetting(String defaultCareSetting) {
        this.defaultCareSetting = defaultCareSetting;
    }

    public String getDefaultDepartment() {
        return defaultDepartment;
    }

    public void setDefaultDepartment(String defaultDepartment) {
        this.defaultDepartment = defaultDepartment;
    }

    public String getDefaultNationality() {
        return defaultNationality;
    }

    public void setDefaultNationality(String defaultNationality) {
        this.defaultNationality = defaultNationality;
    }

    public String getDefaultCountryCode() {
        return defaultCountryCode;
    }

    public void setDefaultCountryCode(String defaultCountryCode) {
        this.defaultCountryCode = defaultCountryCode;
    }

    public boolean isAllowDestructiveTests() {
        return allowDestructiveTests;
    }

    public void setAllowDestructiveTests(boolean allowDestructiveTests) {
        this.allowDestructiveTests = allowDestructiveTests;
    }

    public Map<String, String> getRoutes() {
        return routes;
    }

    public void setRoutes(Map<String, String> routes) {
        this.routes = routes;
    }

    public Map<String, String> getEndpoints() {
        return endpoints;
    }

    public void setEndpoints(Map<String, String> endpoints) {
        this.endpoints = endpoints;
    }
}
