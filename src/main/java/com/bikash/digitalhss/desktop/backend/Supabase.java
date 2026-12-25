package com.bikash.digitalhss.desktop.backend;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.net.Http;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Supabase PostgREST client (marks / students / subjects / classes / settings /
 * feedback / logs). Mirrors the Android EnterMarksActivity + the website's
 * result.js / teacher.js. Subject CRUD and teacher-access changes go through
 * SECURITY DEFINER RPCs, not direct table writes (RLS).
 */
public final class Supabase {
    private Supabase() {}

    private static Map<String, String> headers() {
        Map<String, String> h = new HashMap<>();
        h.put("apikey", Config.SUPABASE_ANON_KEY);
        if (Config.SUPABASE_FIREBASE_AUTH && !Config.SUPABASE_URL.startsWith("https://")) {
            throw new IllegalStateException("Secure Supabase connection required");
        }
        h.put("Authorization", "Bearer " + (Config.SUPABASE_FIREBASE_AUTH
                ? FirebaseAuth.currentIdToken() : Config.SUPABASE_ANON_KEY));
        return h;
    }

    private static Map<String, String> writeHeaders() {
        Map<String, String> h = headers();
        h.put("Prefer", "return=representation");
        return h;
    }

    /** Fluent select builder: {@code Supabase.from("students").select("id,name").eq("class_name","9").list()}. */
    public static Query from(String table) {
        return new Query(table);
    }

    public static final class Query {
        private final String table;
        private String select = "*";
        private final List<String> filters = new ArrayList<>();
        private String order;
        private Integer limit;

        Query(String table) { this.table = table; }

        public Query select(String cols) { this.select = cols; return this; }
        public Query eq(String col, Object val) { filters.add(col + "=eq." + enc(String.valueOf(val))); return this; }
        public Query in(String col, List<?> vals) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < vals.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(vals.get(i));
            }
            filters.add(col + "=in.(" + enc(sb.toString()) + ")");
            return this;
        }
        public Query order(String col, boolean ascending) {
            this.order = "order=" + enc(col + "." + (ascending ? "asc" : "desc"));
            return this;
        }
        public Query limit(int n) { this.limit = n; return this; }

        public JsonArray list() {
            StringBuilder url = new StringBuilder(Config.SUPABASE_URL)
                    .append("/rest/v1/").append(table).append("?select=").append(enc(select));
            for (String f : filters) url.append('&').append(f);
            if (order != null) url.append('&').append(order);
            if (limit != null) url.append("&limit=").append(limit);
            JsonElement e = Http.getJson(url.toString(), headers());
            return e == null ? new JsonArray() : e.getAsJsonArray();
        }
    }

    /** INSERT a row (or rows); returns the inserted representation. */
    public static JsonElement insert(String table, Object row) {
        return Http.postJson(Config.SUPABASE_URL + "/rest/v1/" + table, row, writeHeaders());
    }

    /** UPDATE rows matching {@code filters} (e.g. "id=eq.5"). */
    public static JsonElement update(String table, Object patch, String... filters) {
        return Http.patchJson(url(table, filters), patch, writeHeaders());
    }

    /** UPSERT (insert with on-conflict merge). */
    public static JsonElement upsert(String table, Object row, String onConflict) {
        Map<String, String> h = writeHeaders();
        h.put("Prefer", "return=representation,resolution=merge-duplicates");
        String u = Config.SUPABASE_URL + "/rest/v1/" + table + "?on_conflict=" + enc(onConflict);
        return Http.postJson(u, row, h);
    }

    public static void delete(String table, String... filters) {
        Http.delete(url(table, filters), headers());
    }

    /** Call a Postgres function (RPC). */
    public static JsonElement rpc(String fn, Object args) {
        return Http.postJson(Config.SUPABASE_URL + "/rest/v1/rpc/" + fn, args, headers());
    }

    private static String url(String table, String[] filters) {
        StringBuilder u = new StringBuilder(Config.SUPABASE_URL).append("/rest/v1/").append(table);
        for (int i = 0; i < filters.length; i++) {
            u.append(i == 0 ? '?' : '&').append(filters[i]);
        }
        return u.toString();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
