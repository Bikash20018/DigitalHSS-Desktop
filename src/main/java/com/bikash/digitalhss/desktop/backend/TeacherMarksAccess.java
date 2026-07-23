package com.bikash.digitalhss.desktop.backend;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Teacher mark-entry access — port of Android {@code EnterMarksActivity} helpers
 * and the web portal's {@code filterClassesForMarks} / {@code canEnterMarksFor}.
 *
 * <p>Loads {@code get_teacher_subject_access} once and filters classes/subjects
 * so non-admin teachers only see what they are allowed to mark.</p>
 */
public final class TeacherMarksAccess {
    private boolean loaded;
    private boolean admin;
    private final Map<String, Set<String>> allowedByClass = new HashMap<>();

    public boolean isLoaded() { return loaded; }
    public boolean isAdmin() { return admin; }
    public boolean hasAnyGrant() { return admin || !allowedByClass.isEmpty(); }

    /**
     * Blocking network load — call from a background thread ({@code Bg.run}).
     */
    public void loadForCurrentTeacher() {
        loaded = false;
        admin = false;
        allowedByClass.clear();

        String email = Session.get().email;
        if (email == null || email.isBlank()) {
            loaded = true;
            return;
        }

        JsonObject args = new JsonObject();
        args.addProperty("p_teacher_email", email.trim().toLowerCase(Locale.ROOT));
        JsonArray rows = Supabase.rpc("get_teacher_subject_access", args).getAsJsonArray();

        Map<String, Set<String>> allowed = new HashMap<>();
        boolean isAdmin = false;

        for (JsonElement e : rows) {
            JsonObject row = e.getAsJsonObject();
            boolean rowAdmin = bool(row, "is_admin");
            // Match web: ignore inactive / no-marks grants
            if (!bool(row, "active", true) || !bool(row, "can_enter_marks", true)) {
                if (rowAdmin && bool(row, "active", true)) isAdmin = true;
                continue;
            }
            if (rowAdmin) isAdmin = true;

            String className = str(row, "class_name");
            String subjectName = str(row, "subject_name");
            if (className.isEmpty() || subjectName.isEmpty()) continue;
            // Admin rows may still carry class/subject — skip for map (admin sees all)
            if (rowAdmin) continue;

            allowed.computeIfAbsent(normalizeAccessKey(className), k -> new HashSet<>())
                    .add(normalizeAccessKey(subjectName));
        }

        admin = isAdmin;
        allowedByClass.clear();
        allowedByClass.putAll(allowed);
        loaded = true;
    }

    /** Classes the teacher may enter marks for (admin → all). */
    public List<String> filterClasses(List<String> classes) {
        if (admin) return classes == null ? List.of() : new ArrayList<>(classes);
        if (allowedByClass.isEmpty()) return List.of();

        // class "*" with any subject → show all classes; subjects filtered later
        Set<String> wild = allowedByClass.get("*");
        if (wild != null && !wild.isEmpty()) {
            return classes == null ? List.of() : new ArrayList<>(classes);
        }

        List<String> out = new ArrayList<>();
        if (classes == null) return out;
        for (String className : classes) {
            if (hasAnySubjectAccessForClass(className)) out.add(className);
        }
        return out;
    }

    /** Subjects the teacher may enter for {@code className} (admin → all). */
    public List<String> filterSubjects(String className, List<String> subjects) {
        if (admin) return subjects == null ? List.of() : new ArrayList<>(subjects);
        List<String> out = new ArrayList<>();
        if (subjects == null) return out;
        for (String s : subjects) {
            if (canAccessSubject(className, s)) out.add(s);
        }
        return out;
    }

    public boolean canAccessSubject(String className, String subjectName) {
        if (admin) return true;
        if (!loaded || className == null || subjectName == null) return false;
        String classKey = normalizeAccessKey(className);
        String subjectKey = normalizeAccessKey(subjectName);
        return setContainsSubject(allowedByClass.get(classKey), subjectKey)
                || setContainsSpecificWildcardSubject(allowedByClass.get("*"), subjectKey);
    }

    private boolean hasAnySubjectAccessForClass(String className) {
        if (admin) return true;
        String key = normalizeAccessKey(className);
        Set<String> subjects = allowedByClass.get(key);
        Set<String> wildcardSubjects = allowedByClass.get("*");
        return (subjects != null && !subjects.isEmpty())
                || hasSpecificWildcardSubject(wildcardSubjects);
    }

    private static boolean setContainsSubject(Set<String> subjects, String subjectKey) {
        if (subjects == null) return false;
        if (subjects.contains("*") || subjects.contains(subjectKey)) return true;
        String normalized = normalizeSubjectAccessKey(subjectKey);
        for (String subject : subjects) {
            if (normalized.equals(normalizeSubjectAccessKey(subject))) return true;
        }
        return false;
    }

    private static boolean hasSpecificWildcardSubject(Set<String> subjects) {
        if (subjects == null) return false;
        for (String subject : subjects) {
            if (!"*".equals(subject)) return true;
        }
        return false;
    }

    private static boolean setContainsSpecificWildcardSubject(Set<String> subjects, String subjectKey) {
        if (subjects == null || "*".equals(subjectKey)) return false;
        if (subjects.contains(subjectKey)) return true;
        String normalized = normalizeSubjectAccessKey(subjectKey);
        for (String subject : subjects) {
            if (!"*".equals(subject) && normalized.equals(normalizeSubjectAccessKey(subject))) {
                return true;
            }
        }
        return false;
    }

    static String normalizeAccessKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    /** maths → mathematics, strip leading "compulsory ". */
    static String normalizeSubjectAccessKey(String value) {
        String normalized = normalizeAccessKey(value).replaceAll("\\s+", " ");
        if (normalized.startsWith("compulsory ")) {
            normalized = normalized.substring("compulsory ".length()).trim();
        }
        if ("maths".equals(normalized)) return "mathematics";
        return normalized;
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && o.get(k).getAsBoolean();
    }

    /** Missing / null → {@code defaultIfMissing} (web treats missing as true for active flags). */
    private static boolean bool(JsonObject o, String k, boolean defaultIfMissing) {
        if (!o.has(k) || o.get(k).isJsonNull()) return defaultIfMissing;
        return o.get(k).getAsBoolean();
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString().trim() : "";
    }

    /** Convenience for access-summary style maps (unused by Enter Marks, kept for reuse). */
    public Map<String, Set<String>> snapshot() {
        Map<String, Set<String>> copy = new LinkedHashMap<>();
        allowedByClass.forEach((k, v) -> copy.put(k, new HashSet<>(v)));
        return copy;
    }
}
