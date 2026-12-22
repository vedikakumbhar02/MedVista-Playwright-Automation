package com.medvista.qa.data;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;

/**
 * Loads structured JSON test fixtures from src/test/resources/testdata.
 */
public final class JsonDataLoader {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonDataLoader() {
    }

    public static JsonNode loadJson(String classpathResource) {
        try (InputStream is = JsonDataLoader.class.getClassLoader().getResourceAsStream(classpathResource)) {
            if (is == null) {
                throw new IllegalArgumentException("Test data resource not found: " + classpathResource);
            }
            return MAPPER.readTree(is);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read JSON test data: " + classpathResource, e);
        }
    }
}
