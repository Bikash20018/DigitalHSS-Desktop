package com.bikash.digitalhss.desktop.backend;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.net.Http;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Base64;
import java.util.Objects;

/**
 * Firebase Authentication via the Identity Toolkit REST API — the same
 * email/password flow the Android FirebaseAuth SDK uses under the hood.
 */
public final class FirebaseAuth {
    private static final String BASE = "https://identitytoolkit.googleapis.com/v1/accounts:";
    private static final String SECURE_TOKEN = "https://securetoken.googleapis.com/v1/token?key=";

    private FirebaseAuth() {}

    /** Sign in; populates and returns the global {@link Session}. */
    public static Session signIn(String email, String password) {
        JsonObject body = new JsonObject();
        body.addProperty("email", email);
        body.addProperty("password", password);
        body.addProperty("returnSecureToken", true);
        JsonObject res = call("signInWithPassword", body);
        return apply(res);
    }

    /** Create an account (student self sign-up). */
    public static Session signUp(String email, String password) {
        JsonObject body = new JsonObject();
        body.addProperty("email", email);
        body.addProperty("password", password);
        body.addProperty("returnSecureToken", true);
        return apply(call("signUp", body));
    }

    /** Send a password-reset email. */
    public static void sendPasswordReset(String email) {
        JsonObject body = new JsonObject();
        body.addProperty("requestType", "PASSWORD_RESET");
        body.addProperty("email", email);
        call("sendOobCode", body);
    }

    /**
     * Try to get a fresh ID token using a stored refresh token.
     * Returns true and populates the Session on success; returns false silently on any error.
     */
    public static boolean tryRefreshToken(String refreshToken) {
        Session session = Session.get();
        String expectedUid = session.localId;
        boolean wasTeacher = session.isTeacher;
        try {
            String form = "grant_type=refresh_token&refresh_token="
                    + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8);
            JsonObject res = Http.postForm(SECURE_TOKEN + Config.FIREBASE_API_KEY, form).getAsJsonObject();
            Session s = Session.get();
            String token = str(res, "id_token");
            String uid = str(res, "user_id");
            if (token == null || token.isBlank() || uid == null || uid.isBlank()
                    || !Objects.equals(expectedUid, s.localId)
                    || (expectedUid != null && !expectedUid.equals(uid))) return false;
            s.idToken = token;
            s.refreshToken = str(res, "refresh_token");
            s.localId = uid;
            s.isTeacher = expectedUid == null || wasTeacher;
            if (s.email == null || s.email.isBlank()) s.email = Session.getSavedEmail();
            return s.idToken != null && !s.idToken.isBlank();
        } catch (Exception e) {
            return false;
        }
    }

    /** Called off the UI thread by Supabase; missing/failed sessions never use the anon bearer. */
    public static synchronized String currentIdToken() {
        Session session = Session.get();
        String uid = session.localId;
        if (uid == null || uid.isBlank() || !session.isLoggedIn()) {
            throw new IllegalStateException("Sign in again to connect to school records");
        }
        if (needsRefresh(session.idToken)) {
            if (session.refreshToken == null || session.refreshToken.isBlank()
                    || !tryRefreshToken(session.refreshToken)) {
                throw new IllegalStateException("Could not refresh your school records session");
            }
        }
        if (!uid.equals(session.localId) || !session.isLoggedIn()) {
            throw new IllegalStateException("Account changed; reopen school records");
        }
        return session.idToken;
    }

    private static boolean needsRefresh(String token) {
        try {
            String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]),
                    StandardCharsets.UTF_8);
            long expiry = JsonParser.parseString(payload).getAsJsonObject().get("exp").getAsLong();
            return expiry <= System.currentTimeMillis() / 1000 + 60;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Set/refresh the display name on the current account. */
    public static void updateProfile(String displayName) {
        Session s = Session.get();
        JsonObject body = new JsonObject();
        body.addProperty("idToken", s.idToken);
        body.addProperty("displayName", displayName);
        body.addProperty("returnSecureToken", false);
        call("update", body);
        s.displayName = displayName;
    }

    private static JsonObject call(String method, JsonObject body) {
        String url = BASE + method + "?key=" + Config.FIREBASE_API_KEY;
        try {
            return Http.postJson(url, body, Map.of()).getAsJsonObject();
        } catch (Http.HttpException e) {
            throw new RuntimeException(friendly(e.body), e);
        }
    }

    private static Session apply(JsonObject res) {
        Session s = Session.get();
        s.localId = str(res, "localId");
        s.email = str(res, "email");
        s.idToken = str(res, "idToken");
        s.refreshToken = str(res, "refreshToken");
        String dn = str(res, "displayName");
        if (dn != null && !dn.isBlank()) s.displayName = dn;
        return s;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    /** Translate Firebase error codes into human-readable messages. */
    private static String friendly(String body) {
        String b = body == null ? "" : body;
        if (b.contains("INVALID_LOGIN_CREDENTIALS") || b.contains("INVALID_PASSWORD")
                || b.contains("EMAIL_NOT_FOUND")) return "Incorrect email or password.";
        if (b.contains("EMAIL_EXISTS")) return "An account with this email already exists.";
        if (b.contains("WEAK_PASSWORD")) return "Password should be at least 6 characters.";
        if (b.contains("INVALID_EMAIL")) return "Please enter a valid email address.";
        if (b.contains("TOO_MANY_ATTEMPTS")) return "Too many attempts. Try again later.";
        if (b.contains("MISSING_PASSWORD")) return "Please enter your password.";
        return "Sign-in failed. Check your connection and try again.";
    }
}
