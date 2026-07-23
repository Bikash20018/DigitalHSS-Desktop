package com.bikash.digitalhss.desktop.backend;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Class-ledger report computation ported 1:1 from the Android ViewReportsActivity
 * (the "View Report" the user referenced). Produces, per student: per-subject
 * TH/PR/Total + grade + status, grand total, percentage, GPA, final grade, pass/
 * absent status, and rank — plus class averages.
 */
public final class ReportCalc {
    public static final double PASS = 35.0;

    private ReportCalc() {}

    // ---- subject full-marks model (with credit + pass defaults like the app) ----
    public static final class SubjectFull {
        public long theoryFull, practicalFull;
        public double creditHours, theoryCredit, practicalCredit, theoryPass, practicalPass;
    }

    public static Map<String, SubjectFull> parseSubjects(JsonArray arr) {
        Map<String, SubjectFull> map = new HashMap<>();
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            long thFull = lng(o, "theory_full");
            long prFull = lng(o, "practical_full");
            if (thFull == 0 && prFull == 0) continue;
            double totalCredit = isNull(o, "credit_hours") ? 1.0 : o.get("credit_hours").getAsDouble();
            double full = thFull + prFull;
            double defTc = full > 0 ? totalCredit * (thFull / full) : totalCredit;
            double defPc = full > 0 ? totalCredit * (prFull / full) : 0.0;
            SubjectFull s = new SubjectFull();
            s.theoryFull = thFull;
            s.practicalFull = prFull;
            s.creditHours = totalCredit;
            s.theoryCredit = isNull(o, "theory_credit") ? defTc : o.get("theory_credit").getAsDouble();
            s.practicalCredit = isNull(o, "practical_credit") ? defPc : o.get("practical_credit").getAsDouble();
            s.theoryPass = Math.ceil(thFull * 0.35);
            s.practicalPass = Math.ceil(prFull * 0.35);
            map.put(o.get("name").getAsString(), s);
        }
        return map;
    }

    // ---- per-student marks + computed report ----
    public static final class SubjectMark {
        public long theory, practical;
        public boolean hasRecord;
    }

    public static final class StudentRep {
        public String roll, name;
        public Map<String, SubjectMark> marks = new HashMap<>();
        public long grandTotal;
        public double percentage, gpa;
        public String finalGrade;
        public boolean overallPassed, absent;
        public int rank;
    }

    // ---- grade helpers (identical thresholds to the app) ----
    public static String gradeFromPercent(double p) {
        if (p >= 90) return "A+";
        if (p >= 80) return "A";
        if (p >= 70) return "B+";
        if (p >= 60) return "B";
        if (p >= 50) return "C+";
        if (p >= 40) return "C";
        if (p >= 35) return "D";
        return "NG";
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
    public static String gradeFromGpa(double g) {
        if (g >= 3.6) return "A+";
        if (g >= 3.2) return "A";
        if (g >= 2.8) return "B+";
        if (g >= 2.4) return "B";
        if (g >= 2.0) return "C+";
        if (g >= 1.6) return "C";
        if (g > 0) return "D";
        return "NG";
    }

    public static String markWithGrade(long mark, long fullMark) {
        if (fullMark <= 0) return String.valueOf(mark);
        return mark + " " + gradeFromPercent(mark * 100.0 / fullMark);
    }

    public static boolean isSubjectPassed(SubjectFull f, long th, long pr) {
        if (f == null) return false;
        boolean thOk = f.theoryFull <= 0 || th >= f.theoryPass;
        boolean prOk = f.practicalFull <= 0 || pr >= f.practicalPass;
        return thOk && prOk;
    }

    public static boolean isAbsent(SubjectFull f, SubjectMark m) {
        if (m == null || !m.hasRecord || f == null) return false;
        return (f.theoryFull > 0 && m.theory == 0) || (f.practicalFull > 0 && m.practical == 0);
    }

    public static double subjectGpa(SubjectFull f, long th, long pr) {
        if (f == null || !isSubjectPassed(f, th, pr)) return 0.0;
        double w = 0, used = 0;
        if (f.theoryFull > 0 && f.theoryCredit > 0) {
            w += gradePointFromPercent(th * 100.0 / f.theoryFull) * f.theoryCredit;
            used += f.theoryCredit;
        }
        if (f.practicalFull > 0 && f.practicalCredit > 0) {
            w += gradePointFromPercent(pr * 100.0 / f.practicalFull) * f.practicalCredit;
            used += f.practicalCredit;
        }
        return used > 0 ? w / used : 0.0;
    }

    /** Compute one student's report over the given subject columns. */
    public static void compute(StudentRep r, List<String> subjects, Map<String, SubjectFull> fulls) {
        long grandTotal = 0, grandFull = 0;
        int passed = 0, total = subjects.size();
        boolean absent = false, missingSetting = false;
        double weightedGp = 0, usedCredit = 0;

        for (String subj : subjects) {
            SubjectMark m = r.marks.get(subj);
            SubjectFull f = fulls.get(subj);
            long th = m != null ? m.theory : 0;
            long pr = m != null ? m.practical : 0;
            grandTotal += th + pr;
            if (f == null) { missingSetting = true; continue; }
            grandFull += f.theoryFull + f.practicalFull;

            boolean absentInSubj = isAbsent(f, m);
            boolean subjectPassed = isSubjectPassed(f, th, pr);
            if (absentInSubj) absent = true;
            if (subjectPassed) passed++;
            if (subjectPassed && !absentInSubj) {
                if (f.theoryFull > 0 && f.theoryCredit > 0) {
                    weightedGp += gradePointFromPercent(th * 100.0 / f.theoryFull) * f.theoryCredit;
                    usedCredit += f.theoryCredit;
                }
                if (f.practicalFull > 0 && f.practicalCredit > 0) {
                    weightedGp += gradePointFromPercent(pr * 100.0 / f.practicalFull) * f.practicalCredit;
                    usedCredit += f.practicalCredit;
                }
            }
        }
        r.grandTotal = grandTotal;
        r.percentage = grandFull > 0 ? grandTotal * 100.0 / grandFull : 0;
        r.overallPassed = total > 0 && !missingSetting && passed == total && !absent;
        r.gpa = r.overallPassed && usedCredit > 0 ? weightedGp / usedCredit : 0.0;
        r.finalGrade = r.overallPassed ? gradeFromGpa(r.gpa) : "NG";
        r.absent = absent;
    }

    /** Rank passed (non-absent) students by GPA, then grand total; ties share a rank. */
    public static void assignRanks(List<StudentRep> reports) {
        List<StudentRep> ranked = new ArrayList<>();
        for (StudentRep r : reports) if (r.overallPassed && !r.absent) ranked.add(r);
        ranked.sort((a, b) -> {
            int c = Double.compare(b.gpa, a.gpa);
            return c != 0 ? c : Long.compare(b.grandTotal, a.grandTotal);
        });
        for (int i = 0; i < ranked.size(); i++) {
            StudentRep cur = ranked.get(i);
            if (i == 0) cur.rank = 1;
            else {
                StudentRep prev = ranked.get(i - 1);
                boolean same = Math.abs(cur.gpa - prev.gpa) < 0.0001 && cur.grandTotal == prev.grandTotal;
                cur.rank = same ? prev.rank : i + 1;
            }
        }
        for (StudentRep r : reports) if (!r.overallPassed || r.absent) r.rank = 0;
    }

    private static long lng(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsLong() : 0;
    }
    private static boolean isNull(JsonObject o, String k) {
        return !o.has(k) || o.get(k).isJsonNull();
    }
}
