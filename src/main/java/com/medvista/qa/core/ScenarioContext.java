package com.medvista.qa.core;

import com.medvista.qa.api.models.IpJourneyState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-local typed scenario state holder shared across page flows, API seeding helpers,
 * and teardown hooks within a single test execution.
 */
public final class ScenarioContext {

    private static final ThreadLocal<IpJourneyState> JOURNEY_TL = ThreadLocal.withInitial(IpJourneyState::new);
    private static final ThreadLocal<Map<String, Object>> ATTRIBUTES_TL = ThreadLocal.withInitial(ConcurrentHashMap::new);

    private ScenarioContext() {
    }

    public static IpJourneyState journey() {
        return JOURNEY_TL.get();
    }

    public static void put(String key, Object value) {
        ATTRIBUTES_TL.get().put(key, value);
    }

    @SuppressWarnings("unchecked")
    public static <T> T get(String key, Class<T> type) {
        Object val = ATTRIBUTES_TL.get().get(key);
        return type.cast(val);
    }

    public static void reset() {
        JOURNEY_TL.remove();
        ATTRIBUTES_TL.remove();
    }
}
