package com.medvista.qa.config;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Strongly typed framework runtime configuration loaded from config/framework.yml
 * and overridden by JVM system properties or environment variables.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class FrameworkConfig {

    private String defaultEnv = "dev";
    private String browser = "chromium";
    private boolean headless = true;
    private double slowMoMs = 0;
    private double defaultTimeoutMs = 20000;
    private double navigationTimeoutMs = 45000;
    private double apiTimeoutMs = 30000;
    private int viewportWidth = 1440;
    private int viewportHeight = 900;
    private String recordTrace = "onFailure";
    private String recordVideo = "onFailure";
    private boolean captureScreenshotOnFailure = true;
    private String artifactsDir = "target/test-artifacts";
    private String storageStateDir = "target/storage-state";
    private boolean allowMutations = false;
    private int retryCount = 1;

    public String getDefaultEnv() {
        return defaultEnv;
    }

    public void setDefaultEnv(String defaultEnv) {
        this.defaultEnv = defaultEnv;
    }

    public String getBrowser() {
        return browser;
    }

    public void setBrowser(String browser) {
        this.browser = browser;
    }

    public boolean isHeadless() {
        return headless;
    }

    public void setHeadless(boolean headless) {
        this.headless = headless;
    }

    public double getSlowMoMs() {
        return slowMoMs;
    }

    public void setSlowMoMs(double slowMoMs) {
        this.slowMoMs = slowMoMs;
    }

    public double getDefaultTimeoutMs() {
        return defaultTimeoutMs;
    }

    public void setDefaultTimeoutMs(double defaultTimeoutMs) {
        this.defaultTimeoutMs = defaultTimeoutMs;
    }

    public double getNavigationTimeoutMs() {
        return navigationTimeoutMs;
    }

    public void setNavigationTimeoutMs(double navigationTimeoutMs) {
        this.navigationTimeoutMs = navigationTimeoutMs;
    }

    public double getApiTimeoutMs() {
        return apiTimeoutMs;
    }

    public void setApiTimeoutMs(double apiTimeoutMs) {
        this.apiTimeoutMs = apiTimeoutMs;
    }

    public int getViewportWidth() {
        return viewportWidth;
    }

    public void setViewportWidth(int viewportWidth) {
        this.viewportWidth = viewportWidth;
    }

    public int getViewportHeight() {
        return viewportHeight;
    }

    public void setViewportHeight(int viewportHeight) {
        this.viewportHeight = viewportHeight;
    }

    public String getRecordTrace() {
        return recordTrace;
    }

    public void setRecordTrace(String recordTrace) {
        this.recordTrace = recordTrace;
    }

    public String getRecordVideo() {
        return recordVideo;
    }

    public void setRecordVideo(String recordVideo) {
        this.recordVideo = recordVideo;
    }

    public boolean isCaptureScreenshotOnFailure() {
        return captureScreenshotOnFailure;
    }

    public void setCaptureScreenshotOnFailure(boolean captureScreenshotOnFailure) {
        this.captureScreenshotOnFailure = captureScreenshotOnFailure;
    }

    public String getArtifactsDir() {
        return artifactsDir;
    }

    public void setArtifactsDir(String artifactsDir) {
        this.artifactsDir = artifactsDir;
    }

    public String getStorageStateDir() {
        return storageStateDir;
    }

    public void setStorageStateDir(String storageStateDir) {
        this.storageStateDir = storageStateDir;
    }

    public boolean isAllowMutations() {
        return allowMutations;
    }

    public void setAllowMutations(boolean allowMutations) {
        this.allowMutations = allowMutations;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }
}
