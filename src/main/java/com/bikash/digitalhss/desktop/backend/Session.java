package com.bikash.digitalhss.desktop.backend;

import java.util.prefs.Preferences;

/**
 * Holds the signed-in user and Firebase ID/refresh tokens for the running app,
 * mirroring the Android app's FirebaseAuth current-user + loginPrefs state.
 * Refresh token is persisted via Java Preferences so auto-login works across restarts.
 */
public final class Session {
    private static Session INSTANCE;
    private static final Preferences PREFS = Preferences.userNodeForPackage(Session.class);

    public String localId;     // Firebase uid
    public String email;
    public String displayName;
    public String photoUrl;
    public String idToken;     // Firebase ID token (attach to RTDB calls)
    public String refreshToken;
    public boolean isTeacher;  // chosen role for this session

    private Session() {}

    public static Session get() {
        if (INSTANCE == null) INSTANCE = new Session();
        return INSTANCE;
    }

    public boolean isLoggedIn() {
        return idToken != null && !idToken.isBlank();
    }

    /** Persist refresh token and email for auto-login on next launch. */
    public void save() {
        if (refreshToken != null && !refreshToken.isBlank()) PREFS.put("refreshToken", refreshToken);
        if (email != null && !email.isBlank()) PREFS.put("email", email);
    }

    /** Erase persisted credentials (called on sign-out). */
    public void clearSaved() {
        PREFS.remove("refreshToken");
        PREFS.remove("email");
    }

    public static String getSavedRefreshToken() { return PREFS.get("refreshToken", null); }
    public static String getSavedEmail()        { return PREFS.get("email", null); }

    /** Clear in-memory session and erase persisted credentials. */
    public void clear() {
        clearSaved();
        localId = email = displayName = photoUrl = idToken = refreshToken = null;
        isTeacher = false;
    }
}
