package com.bikash.digitalhss.desktop.net;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * Tiny REST helper over java.net.http. All backend clients use this.
 * Methods are synchronous and meant to be called off the JavaFX thread
 * (see {@link com.bikash.digitalhss.desktop.util.Bg}).
 */
public final class Http {
    public static final Gson GSON = new Gson();

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private Http() {}

    /** Thrown for non-2xx responses; carries status + body for diagnostics. */
    public static final class HttpException extends RuntimeException {
        public final int status;
        public final String body;
        public HttpException(int status, String body) {
            super("HTTP " + status + ": " + body);
            this.status = status;
            this.body = body;
        }
    }

    public static JsonElement getJson(String url) {
        return getJson(url, Map.of());
    }

    public static JsonElement getJson(String url, Map<String, String> headers) {
        return parse(send(builder(url, headers).GET().build()));
    }

    public static JsonElement postForm(String url, String formBody) {
        return parse(send(builder(url, Map.of())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                .build()));
    }

    public static JsonElement postJson(String url, Object body, Map<String, String> headers) {
        return parse(send(builder(url, headers)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                .build()));
    }

    public static JsonElement putJson(String url, Object body, Map<String, String> headers) {
        return parse(send(builder(url, headers)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                .build()));
    }

    public static JsonElement patchJson(String url, Object body, Map<String, String> headers) {
        return parse(send(builder(url, headers)
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(GSON.toJson(body), StandardCharsets.UTF_8))
                .build()));
    }

    public static void delete(String url, Map<String, String> headers) {
        send(builder(url, headers).DELETE().build());
    }

    /** Raw bytes (for PDFs / images from Storage). */
    public static byte[] getBytes(String url) {
        try {
            HttpResponse<byte[]> r = CLIENT.send(
                    builder(url, Map.of()).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() / 100 != 2) {
                throw new HttpException(r.statusCode(), "binary body");
            }
            return r.body();
        } catch (HttpException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static HttpRequest.Builder builder(String url, Map<String, String> headers) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30));
        headers.forEach(b::header);
        return b;
    }

    private static String send(HttpRequest req) {
        try {
            HttpResponse<String> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() / 100 != 2) {
                throw new HttpException(r.statusCode(), r.body());
            }
            return r.body();
        } catch (HttpException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static JsonElement parse(String body) {
        if (body == null || body.isBlank() || body.equals("null")) return null;
        return JsonParser.parseString(body);
    }
}
