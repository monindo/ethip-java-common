package com.monindo.protocol.ethip.registry;

import java.util.HashMap;
import java.util.Map;

/** Names of CIP general status codes, for diagnostics and messages. Unknown values keep their number. */
public final class StatusNames {

    private static final String[] GENERAL = {"success", "connection failure", "resource unavailable",
        "invalid parameter value", "path segment error", "path destination unknown", "partial transfer",
        "connection lost", "service not supported", "invalid attribute value", "attribute list error",
        "already in requested mode/state", "object state conflict", "object already exists", "attribute not settable",
        "privilege violation", "device state conflict", "reply data too large", "fragmentation of a primitive value",
        "not enough data", "attribute not supported", "too much data", "object does not exist",
        "service fragmentation sequence not in progress", "no stored attribute data", "store operation failure",
        "routing failure, request packet too large", "routing failure, response packet too large",
        "missing attribute list entry data", "invalid attribute value list", "embedded service error",
        "vendor specific error", "invalid parameter", "write-once value or medium already written",
        "invalid reply received", null, null, "key failure in path", "path size invalid",
        "unexpected attribute in list", "invalid member ID", "member not settable"};

    private StatusNames() {
    }

    /** {@return the names of the general status codes that have one, by code} */
    public static Map<Integer, String> general() {
        Map<Integer, String> m = new HashMap<>();
        for (int i = 0; i < GENERAL.length; i++) {
            if (GENERAL[i] != null) {
                m.put(i, GENERAL[i]);
            }
        }
        return m;
    }

    /**
     * {@return the name of a general status code, or {@code "status "} and the number for an unknown code}
     *
     * @param code the general status code
     */
    public static String general(int code) {
        String name = code >= 0 && code < GENERAL.length ? GENERAL[code] : null;
        return name != null ? name : "status " + code;
    }
}
