package com.medvista.qa.api;

import com.medvista.qa.security.SecretMasker;

/**
 * Runtime exception raised when a Playwright APIRequestContext call fails or returns an unexpected status.
 */
public class ApiException extends RuntimeException {

    private final int status;
    private final String method;
    private final String path;
    private final String responseBody;

    public ApiException(int status, String method, String path, String responseBody) {
        super(String.format("API %s %s failed with HTTP %d: %s",
                method, path, status, SecretMasker.mask(responseBody)));
        this.status = status;
        this.method = method;
        this.path = path;
        this.responseBody = SecretMasker.mask(responseBody);
    }

    public int getStatus() {
        return status;
    }

    public String getMethod() {
        return method;
    }

    public String getPath() {
        return path;
    }

    public String getResponseBody() {
        return responseBody;
    }
}
