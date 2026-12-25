package com.bikash.digitalhss.desktop.backend;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Grading computation ported 1:1 from CompeteResultView.java (and the website's
 * result.js), so desktop results match the Android app and website exactly:
 *   - per-component grade point from percentage
 *   - subject GPA = credit-weighted average of theory/practical grade points
 *   - subject is "NG" if any taken component is below the 35% pass mark
 *   - overall GPA = credit-weighted average of subject GPAs
 */
public final class Grading {
    public static final double PASS_PERCENT = 35; // DEFAULT_PASS_PERCENT in NewMarking.java

    private Grading() {}

    /** Fixed Class 11/12 Technical credits from the grade-sheet workbook. */
    public static double technicalCredit(String name, double fallback) {
        return switch (name == null ? "" : name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "")) {
            case "nepali", "cnepali", "cnep", "math", "maths", "cmath", "cmaths", "physics", "chemistry" -> 3;
            case "english", "cenglish", "ceng", "java", "coa", "os", "wmad", "cn", "ct", "sep", "vp" -> 4;
            default -> fallback;
        };
    }

    public static double gradePointFromPercent(double p) {
        if (p >= 90) return 4.0;
        if (p >= 80) return 3.6;
        if (p >= 70) return 3.2;
        if (p >= 60) return 2.8;
        if (p >= 50) return 2.4;
        if (p >= 40) return 2.0;
        if (p >= 35) return 1.6;
        return 0.0;
    }

    public static String gradeFromGpa(double gpa) {
        if (gpa >= 3.6) return "A+";
        if (gpa >= 3.2) return "A";
        if (gpa >= 2.8) return "B+";
        if (gpa >= 2.4) return "B";
        if (gpa >= 2.0) return "C+";
        if (gpa >= 1.6) return "C";
        if (gpa > 0) return "D";
        return "NG";
    }

    /** Per-subject computed row. */
    public static final class Row {
        public String subject;
        public Double theory, practical;
        public double theoryFull, practicalFull;
        public double obtained, fullMark, gpa;
        public String grade;
        public double creditHours;
        public boolean passed;
    }

    public static final class Result {
        public List<Row> rows;
        public double overallGpa;
        public String overallGrade;
        public boolean passedAll;
    }

    public static Row computeSubjectRow(JsonObject mark, JsonObject subj) {
        Row r = new Row();
        r.subject = str(mark, "subject_name");

        double theoryFull = subj != null ? num(subj, "theory_full", 100) : 100;
        double practicalFull = subj != null ? num(subj, "practical_full", 0) : 0;
        double ch = subj != null ? num(subj, "credit_hours", 0) : 0;
        double tc = subj != null ? num(subj, "theory_credit", 0) : 0;
        double pc = subj != null ? num(subj, "practical_credit", 0) : 0;
        if (tc == 0 && pc == 0) {
            tc = theoryFull > 0 ? (ch != 0 ? ch : 1) : 0;
            pc = practicalFull > 0 ? (ch != 0 ? ch : 1) : 0;
        }

        Double theory = numOrNull(mark, "theory_marks");
        Double practical = numOrNull(mark, "practical_marks");

        double weightedGp = 0, usedCredit = 0;
        boolean passed = true;

        if (theoryFull > 0 && theory != null) {
            double pct = theory * 100 / theoryFull;
            weightedGp += gradePointFromPercent(pct) * tc;
            usedCredit += tc;
            if (pct < PASS_PERCENT) passed = false;
        }
        if (practicalFull > 0 && practical != null) {
            double pct = practical * 100 / practicalFull;
            weightedGp += gradePointFromPercent(pct) * pc;
            usedCredit += pc;
            if (pct < PASS_PERCENT) passed = false;
        }

        double subjectGpa = usedCredit > 0 ? weightedGp / usedCredit : 0;
        r.theory = theory;
        r.practical = practical;
        r.theoryFull = theoryFull;
        r.practicalFull = practicalFull;
        r.obtained = (theory != null ? theory : 0) + (practical != null ? practical : 0);
        r.fullMark = theoryFull + practicalFull;
        r.gpa = subjectGpa;
        r.grade = passed ? gradeFromGpa(subjectGpa) : "NG";
        r.creditHours = ch;
        r.passed = passed;
        return r;
    }

    public static Result computeResult(List<JsonObject> marks, Map<String, JsonObject> subjectsMap) {
        Result res = new Result();
        res.rows = new ArrayList<>();
        double weightedGp = 0, totalCredit = 0;
        boolean passedAll = true;
        for (JsonObject m : marks) {
            Row r = computeSubjectRow(m, subjectsMap.get(str(m, "subject_name")));
            res.rows.add(r);
            double credit = r.creditHours != 0 ? r.creditHours : 1;
            weightedGp += r.gpa * credit;
            totalCredit += credit;
            if (!r.passed) passedAll = false;
        }
        res.overallGpa = totalCredit > 0 ? weightedGp / totalCredit : 0;
        res.passedAll = passedAll;
        res.overallGrade = passedAll ? gradeFromGpa(res.overallGpa) : "NG";
        return res;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }
    private static double num(JsonObject o, String k, double def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : def;
    }
    private static Double numOrNull(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : null;
    }
}
