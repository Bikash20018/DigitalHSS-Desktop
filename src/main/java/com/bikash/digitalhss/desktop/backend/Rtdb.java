package com.bikash.digitalhss.desktop.backend;

import com.bikash.digitalhss.desktop.net.Http;
import com.google.gson.JsonElement;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Firebase Realtime Database REST client. The app uses several RTDB instances
 * (notices, school details, quiz, marksheet, FB token, …) — each call takes the
 * instance base URL plus a path. The session ID token is attached when present.
 */
public final class Rtdb {
    private Rtdb() {}

    /** GET {dbUrl}/{path}.json — returns the JSON tree at that node (or null). */
    public static JsonElement get(String dbUrl, String path) {
        return Http.getJson(url(dbUrl, path), Map.of());
    }

    /** PUT (overwrite) the node. */
    public static void put(String dbUrl, String path, Object value) {
        Http.putJson(url(dbUrl, path), value, Map.of());
    }

    /** PATCH (merge) the node. */
    public static void patch(String dbUrl, String path, Object value) {
        Http.patchJson(url(dbUrl, path), value, Map.of());
    }

    /** POST (push) a child with a generated key; returns the new key. */
    public static String push(String dbUrl, String path, Object value) {
        JsonElement r = Http.postJson(url(dbUrl, path), value, Map.of());
        return r != null && r.getAsJsonObject().has("name")
                ? r.getAsJsonObject().get("name").getAsString() : null;
    }

    public static void remove(String dbUrl, String path) {
        Http.delete(url(dbUrl, path), Map.of());
    }

    private static String url(String dbUrl, String path) {
        String p = path == null ? "" : path.replaceAll("^/+", "");
        StringBuilder u = new StringBuilder(dbUrl);
        if (!dbUrl.endsWith("/")) u.append('/');
        u.append(p).append(".json");
        String token = Session.get().idToken;
        if (token != null && !token.isBlank()) {
            u.append("?auth=").append(URLEncoder.encode(token, StandardCharsets.UTF_8));
        }
        return u.toString();
    }
}
