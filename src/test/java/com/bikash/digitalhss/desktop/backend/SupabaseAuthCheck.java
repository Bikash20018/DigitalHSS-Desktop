package com.bikash.digitalhss.desktop.backend;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.HashMap;
import java.util.prefs.AbstractPreferences;
import java.util.prefs.Preferences;
import java.util.prefs.PreferencesFactory;

/** Offline boundary check; never signs in, refreshes, or changes saved credentials. */
public final class SupabaseAuthCheck {
    public static void main(String[] args) throws Exception {
        System.setProperty("java.util.prefs.PreferencesFactory", MemoryPreferences.class.getName());
        boolean enabled = args.length == 0 || Boolean.parseBoolean(args[0]);
        System.setProperty("SUPABASE_FIREBASE_AUTH", Boolean.toString(enabled));
        System.setProperty("SUPABASE_ANON_KEY", "public-test-key");
        Session session = Session.get();
        session.localId = "teacher-1";
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"exp\":" + (System.currentTimeMillis() / 1000 + 3600) + "}")
                        .getBytes(StandardCharsets.UTF_8));
        session.idToken = "header." + payload + ".test-signature";
        Method headers = Supabase.class.getDeclaredMethod("headers");
        headers.setAccessible(true);
        @SuppressWarnings("unchecked") Map<String, String> result = (Map<String, String>) headers.invoke(null);
        if (!"public-test-key".equals(result.get("apikey"))) throw new AssertionError("Project key lost");
        String expected = enabled ? "Bearer " + session.idToken : "Bearer public-test-key";
        if (!expected.equals(result.get("Authorization"))) throw new AssertionError("Wrong authorization identity");
        session.localId = session.idToken = session.refreshToken = null;
        if (enabled) {
            try { headers.invoke(null); throw new AssertionError("Missing session fell back to anon"); }
            catch (InvocationTargetException expectedFailure) {
                if (!(expectedFailure.getCause() instanceof IllegalStateException)) throw expectedFailure;
            }
        }
        System.out.println("Native Supabase auth checks passed (enabled=" + enabled + ")");
    }

    public static final class MemoryPreferences implements PreferencesFactory {
        private final Preferences root = new Node(null, "");
        public Preferences systemRoot() { return root; }
        public Preferences userRoot() { return root; }
    }
    private static final class Node extends AbstractPreferences {
        private final Map<String, String> values = new HashMap<>();
        Node(AbstractPreferences parent, String name) { super(parent, name); }
        protected void putSpi(String key, String value) { values.put(key, value); }
        protected String getSpi(String key) { return values.get(key); }
        protected void removeSpi(String key) { values.remove(key); }
        protected void removeNodeSpi() { values.clear(); }
        protected String[] keysSpi() { return values.keySet().toArray(new String[0]); }
        protected String[] childrenNamesSpi() { return new String[0]; }
        protected AbstractPreferences childSpi(String name) { return new Node(this, name); }
        protected void syncSpi() {}
        protected void flushSpi() {}
    }
}
