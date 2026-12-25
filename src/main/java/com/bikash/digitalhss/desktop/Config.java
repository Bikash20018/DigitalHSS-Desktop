package com.bikash.digitalhss.desktop;

/**
 * Backend configuration. Mirrors the Android app (google-services.json,
 * SupabaseConfig.java, the various FirebaseHelper DB URLs) and the website's
 * js/config.js. The Firebase web API key and Supabase anon key are public by
 * design — access control lives in Firebase Security Rules + Supabase RLS.
 */
public final class Config {
    private Config() {}

    // Opt in only after the coordinated Firebase/Supabase backend rollout.
    public static final boolean SUPABASE_FIREBASE_AUTH =
            Boolean.parseBoolean(System.getProperty("SUPABASE_FIREBASE_AUTH", "false"));

    // --- Main Firebase project (Auth + general RTDB + Storage) ---
    public static final String FIREBASE_API_KEY = "AIzaSyBKxwm1CjBmt08Gv4hdBcU-57zNvR8QUpY";
    public static final String FIREBASE_PROJECT_ID = "school-bb8a1";
    public static final String FIREBASE_DB_URL = "https://school-bb8a1-default-rtdb.firebaseio.com";
    public static final String STORAGE_BUCKET = "school-bb8a1.firebasestorage.app";

    // --- Supabase (marks / students / subjects / classes) ---
    // Allow override via -D system properties (wired from local.properties in build.gradle).
    public static final String SUPABASE_URL =
            System.getProperty("SUPABASE_URL", "https://npusehrirldrukiempqm.supabase.co");
    public static final String SUPABASE_ANON_KEY =
            System.getProperty("SUPABASE_ANON_KEY", "sb_publishable_J6mKEM6ZJY2_uNiX2VXuRA_pKUdtr1v");

    // --- Additional Firebase RTDB instances (each its own project/db) ---
    public static final String NOTICE_DB_URL = "https://school-noticeboard.firebaseio.com";
    public static final String MESSAGES_DB_URL = "https://school-noticeboard.firebaseio.com"; // node: in_app_messages
    public static final String SCHOOL_DETAILS_DB_URL = "https://schooldetails.firebaseio.com"; // node: schooldetails/school
    public static final String QUIZ_DB_URL = "https://school-quizatest2082-2c949.firebaseio.com"; // node: questions
    public static final String CLASS1112_DB_URL = "https://school-class10.firebaseio.com";
    public static final String MARKSHEET_DB_URL = "https://erokanunoruiz2082aaaa-394f5.firebaseio.com";

    // --- Facebook page feed (the app's student home screen) ---
    public static final String FB_TOKEN_DB_URL = "https://erokanunoruiz2082aaaa-394f5.firebaseio.com";
    public static final String FB_TOKEN_NODE = "facebooktoken";
    public static final String FB_PAGE_ID = "284951388899695";
    public static final String FB_GRAPH_BASE = "https://graph.facebook.com/v26.0/";

    // --- Branding ---
    public static final String SCHOOL_NAME = "Haraiya Secondary School";
    public static final String APP_NAME = "Digital HSS";
    public static final String APP_VERSION = "4.17.0";
    public static final String DEFAULT_EXAM_LABEL = "First Terminal Examination 2082";
    public static final String PLAY_STORE_URL =
            "https://play.google.com/store/apps/details?id=com.bikash.digitalhss";

    // Notes / Library — PDF folders in Firebase Storage (DashBoard_Class).
    public static final String[][] NOTE_FOLDERS = {
            {"files9", "Class 9", "#1565C0"},
            {"files10", "Class 10", "#2E7D32"},
            {"files11", "Class 11", "#6A1B9A"},
            {"files12", "Class 12", "#BF360C"},
    };

    // Theme
    public static final String PRIMARY = "#1565C0";
}
