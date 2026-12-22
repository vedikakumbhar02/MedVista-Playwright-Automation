package com.medvista.qa.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.security.SecretMasker;
import com.microsoft.playwright.APIRequest;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.options.RequestOptions;
import io.qameta.allure.Allure;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * Shared Playwright APIRequestContext wrapper providing JSON serialization,
 * bearer-token management, Allure step tracing, and credential redaction.
 */
public class ApiClient implements AutoCloseable {

    private static final Logger LOG = LogManager.getLogger(ApiClient.class);
    protected static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());

    private APIRequestContext context;
    private String bearerToken;

    public ApiClient() {
        rebuildContext(null);
    }

    public void setBearerToken(String token) {
        if (token != null && !token.trim().isEmpty()) {
            SecretMasker.registerSecret(token);
        }
        rebuildContext(token);
    }

    private void rebuildContext(String token) {
        if (this.context != null) {
            this.context.dispose();
        }
        this.bearerToken = token;
        ConfigManager cfg = ConfigManager.getInstance();
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", "application/json");
        headers.put("Content-Type", "application/json");
        if (token != null && !token.trim().isEmpty()) {
            headers.put("Authorization", "Bearer " + token);
        }

        this.context = PlaywrightManager.getPlaywright().request().newContext(
                new APIRequest.NewContextOptions()
                        .setBaseURL(cfg.environment().getApiBaseUrl())
                        .setTimeout(cfg.framework().getApiTimeoutMs())
                        .setExtraHTTPHeaders(headers));
    }

    public String getBearerToken() {
        return bearerToken;
    }

    public APIResponse getRaw(String path) {
        return execute("GET", path, () -> context.get(path));
    }

    public JsonNode getJson(String path) {
        APIResponse response = getRaw(path);
        return parseJsonOrThrow("GET", path, response);
    }

    public APIResponse postRaw(String path, Object body) {
        return execute("POST", path, () -> context.post(path, RequestOptions.create().setData(body)));
    }

    public JsonNode postJson(String path, Object body) {
        APIResponse response = postRaw(path, body);
        return parseJsonOrThrow("POST", path, response);
    }

    public APIResponse putRaw(String path, Object body) {
        return execute("PUT", path, () -> context.put(path, RequestOptions.create().setData(body)));
    }

    public JsonNode putJson(String path, Object body) {
        APIResponse response = putRaw(path, body);
        return parseJsonOrThrow("PUT", path, response);
    }

    private APIResponse execute(String method, String path, java.util.function.Supplier<APIResponse> call) {
        LOG.debug("API {} {}", method, path);
        APIResponse response = Allure.step(String.format("API %s %s", method, path), call::get);
        LOG.debug("API {} {} -> HTTP {}", method, path, response.status());
        return response;
    }

    private JsonNode parseJsonOrThrow(String method, String path, APIResponse response) {
        String bodyText = response.text();
        if (!response.ok()) {
            throw new ApiException(response.status(), method, path, bodyText);
        }
        if (bodyText == null || bodyText.trim().isEmpty()) {
            return JSON.createObjectNode();
        }
        try {
            return JSON.readTree(bodyText);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to parse JSON from " + method + " " + path + ": " + SecretMasker.mask(bodyText), e);
        }
    }

    @Override
    public void close() {
        if (this.context != null) {
            this.context.dispose();
            this.context = null;
        }
    }
}
