package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Grading;
import com.google.gson.JsonObject;
import javafx.application.Platform;
import javafx.scene.control.CheckBox;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Offline workbook fixtures through the production ledger renderer; no window or backend calls. */
public final class RecordViewTechnicalCheck {
    private static final int[][] THEORY = {
            {62,58,61,61,71,44,40,31,48}, {32,39,27,31,27,24,19,18,21}};
    private static final int[][] PRACTICAL = {
            {24,24,20,24,24,45,48,40,48}, {20,21,18,22,20,38,40,35,45}};
    private static final String[] EXPECTED = {"3.64", "2.48"};

    public static void main(String[] args) throws Exception {
        System.setProperty("prism.order", "sw");
        CountDownLatch complete = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.startup(() -> {
            try {
                for (String cls : new String[]{"11", "12"}) {
                    for (int fixture = 0; fixture < THEORY.length; fixture++) {
                        check(cls, "Technical", THEORY[fixture], PRACTICAL[fixture], true, EXPECTED[fixture], "PASS");
                    }
                    int[] failedTheory = THEORY[0].clone();
                    failedTheory[0] = 0;
                    check(cls, "Technical", failedTheory, PRACTICAL[0], true, "N/A", "FAIL");
                    int[] failedPractical = PRACTICAL[0].clone();
                    failedPractical[0] = 0;
                    check(cls, "Technical", THEORY[0], failedPractical, true, "N/A", "FAIL");
                    check(cls, "Technical", THEORY[0], PRACTICAL[0], false, "N/A", "PASS");
                }
                check("11", "Education", new int[]{62}, new int[]{24}, true, "3.70", "PASS");
                if (Grading.technicalCredit("unknown", 7) != 7) throw new AssertionError("Unknown credit fallback");
                System.out.println("Native Technical workbook fixtures pass for Class 11/12, exports, NG, TH-only and general weighting.");
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                complete.countDown();
            }
        });
        boolean completed = complete.await(30, TimeUnit.SECONDS);
        Platform.exit();
        if (!completed) throw new AssertionError("Native workbook check timed out");
        if (failure.get() != null) throw new AssertionError("Native workbook regression", failure.get());
    }

    private static void check(String cls, String dept, int[] th, int[] pr, boolean practical,
                              String expectedGpa, String expectedStatus) throws Exception {
        RecordViewPage page = new RecordViewPage(cls);
        ((CheckBox) get(page, "practicalSwitch")).setSelected(practical);
        Object selection = inner("Sel");
        set(selection, "cls", cls);
        set(selection, "dept", dept);
        set(selection, "optI", "All");
        set(selection, "optII", "All");
        String[] names = !"Technical".equals(dept) ? new String[]{"C.Eng"}
                : "11".equals(cls)
                ? new String[]{"C.Nepali","C.English","Chemistry","Physics","C.Maths","JAVA","COA","OS","WMAD"}
                : new String[]{"C.Nepali","C.English","Chemistry","Physics","C.Maths","CN","CT","SEP","VP"};
        Method subjectFrom = RecordViewPage.class.getDeclaredMethod("subjectFrom",
                String.class, String.class, String.class, JsonObject.class);
        subjectFrom.setAccessible(true);
        JsonObject marks = new JsonObject();
        List<Object> columns = new ArrayList<>();
        double credits = 0;
        for (int index = 0; index < names.length; index++) {
            String name = names[index];
            String key = name.replace('.', '_');
            JsonObject settings = new JsonObject();
            settings.addProperty("CR", "Technical".equals(dept) ? 99 : 4);
            settings.addProperty("theoryFullMark", index < 5 ? 75 : 50);
            settings.addProperty("practicalFullMark", index < 5 ? 25 : 50);
            Object subject = subjectFrom.invoke(page, key, name, dept, settings);
            credits += (double) get(subject, "thCr") + (double) get(subject, "prCr");
            Object column = inner("RvColumn", name);
            @SuppressWarnings("unchecked") List<Object> subjects = (List<Object>) get(column, "subjects");
            subjects.add(subject);
            columns.add(column);
            JsonObject mark = new JsonObject();
            mark.addProperty("TH", th[index]);
            mark.addProperty("PR", pr[index]);
            marks.add(key, mark);
        }
        if ("Technical".equals(dept) && Math.abs(credits - 32) > 1e-10) {
            throw new AssertionError("Technical credits must total 32, got " + credits);
        }
        Object student = inner("RvStudent");
        set(student, "roll", "1");
        set(student, "name", "Workbook fixture");
        set(student, "department", dept);
        set(student, "classLevel", cls);
        set(student, "marks", marks);
        Object cache = inner("RvCache");
        set(cache, "sel", selection);
        set(cache, "cols", columns);
        set(cache, "students", List.of(student));
        set(page, "cache", cache);
        Method render = RecordViewPage.class.getDeclaredMethod("render");
        render.setAccessible(true);
        render.invoke(page);
        @SuppressWarnings("unchecked") List<String> headers = (List<String>) get(page, "exportHeaders");
        @SuppressWarnings("unchecked") List<List<String>> rows = (List<List<String>>) get(page, "exportRows");
        String actualGpa = rows.get(0).get(headers.indexOf(practical ? "FGPA" : "FGPA (N/A)"));
        String actualStatus = rows.get(0).get(headers.indexOf("Status"));
        if (!expectedGpa.equals(actualGpa) || !expectedStatus.equals(actualStatus)) {
            throw new AssertionError(cls + " " + dept + ": expected " + expectedGpa + " " + expectedStatus
                    + ", got " + actualGpa + " " + actualStatus);
        }
    }

    private static Object inner(String name, Object... values) throws Exception {
        Class<?> type = Class.forName(RecordViewPage.class.getName() + "$" + name);
        Constructor<?> constructor = type.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        return constructor.newInstance(values);
    }

    private static Object get(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}
