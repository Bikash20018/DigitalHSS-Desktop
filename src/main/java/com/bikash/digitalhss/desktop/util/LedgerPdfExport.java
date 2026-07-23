package com.bikash.digitalhss.desktop.util;

import com.bikash.digitalhss.desktop.App;
import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.NepaliDateConverter;
import com.bikash.digitalhss.desktop.backend.ReportCalc;
import com.bikash.digitalhss.desktop.backend.ReportCalc.StudentRep;
import com.bikash.digitalhss.desktop.backend.ReportCalc.SubjectFull;
import com.bikash.digitalhss.desktop.backend.ReportCalc.SubjectMark;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * View-Reports PDF — layout ported from Android {@code ViewReportsActivity.generatePdfReportInternal}
 * and the web {@code exportLedgerPdf}:
 *
 * <ul>
 *   <li>Centered school header + low-opacity logo watermark</li>
 *   <li>BS date (Latin month names)</li>
 *   <li>Two-row subject headers (TH / PR / Tot / Sts)</li>
 *   <li>Mark + grade cells, failed cells tinted red</li>
 *   <li>Class average row (amber)</li>
 *   <li>Class statistics + signature line (coordinator by class)</li>
 * </ul>
 */
public final class LedgerPdfExport {
    private LedgerPdfExport() {}

    private static final String COORD_BHARAT   = "Bharat Sharma";
    private static final String COORD_CHABILAL = "Chabilal Acharya";
    private static final String COORD_PARSU    = "Parsu Adhikari";
    private static final String COORD_DURGA    = "Durga Prasad Sharma";
    private static final String COORD_FALLBACK = "Bharat Sharma / Chabilal Acharya / Parsu Adhikari / Durga Prasad Sharma";
    private static final String EXAM_COORD     = "Kaladhar Dhakal";
    private static final String PRINCIPAL      = "Meghnath Sharma";

    private static final String[] BS_MONTH_EN = {
            "Baisakh", "Jestha", "Asar", "Shrawan", "Bhadra", "Ashwin",
            "Kartik", "Mangsir", "Poush", "Magh", "Falgun", "Chaitra"
    };

    // Greys matching Android BaseColor(211,211,211) headers
    private static final float[] HDR_BG  = {211 / 255f, 211 / 255f, 211 / 255f};
    private static final float[] AVG_BG  = {255 / 255f, 243 / 255f, 224 / 255f};
    private static final float[] FAIL_BG = {255 / 255f, 200 / 255f, 200 / 255f};
    private static final float[] BORDER  = {120 / 255f, 120 / 255f, 120 / 255f};
    private static final float[] BLACK   = {0f, 0f, 0f};
    private static final float[] DARK    = {60 / 255f, 60 / 255f, 60 / 255f};

    public static File save(Window owner,
                            String className,
                            String examLabel,
                            List<String> subjects,
                            List<StudentRep> students,
                            Map<String, SubjectFull> fulls) throws Exception {
        FileChooser fc = new FileChooser();
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        fc.setInitialFileName("Ledger_" + safeFile(className) + "_" + stamp + ".pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        File file = fc.showSaveDialog(owner);
        if (file == null) return null;

        // Sort by roll like Android
        List<StudentRep> rows = new ArrayList<>(students);
        rows.sort((a, b) -> {
            try {
                return Integer.compare(Integer.parseInt(a.roll.trim()), Integer.parseInt(b.roll.trim()));
            } catch (Exception e) {
                return String.valueOf(a.roll).compareToIgnoreCase(String.valueOf(b.roll));
            }
        });

        int nSubj = subjects == null ? 0 : subjects.size();
        int nCols = 2 + nSubj * 4 + 5;
        float[] colW = new float[nCols];
        colW[0] = 36f;   // roll
        colW[1] = 110f;  // name
        for (int i = 2; i < nCols - 5; i++) colW[i] = 32f;
        colW[nCols - 5] = 48f; // grand
        colW[nCols - 4] = 48f; // %
        colW[nCols - 3] = 36f; // gpa
        colW[nCols - 2] = 32f; // rank
        colW[nCols - 1] = 42f; // remarks

        float tableW = sum(colW);
        float margin = 22f;
        // A3 landscape when table is wider than A4 landscape content area (Android logic)
        boolean a3 = tableW > (PDRectangle.A4.getHeight() - 80f);
        float pageW = a3 ? PDRectangle.A3.getHeight() : PDRectangle.A4.getHeight();
        float pageH = a3 ? PDRectangle.A3.getWidth()  : PDRectangle.A4.getWidth();

        // Scale columns to usable width
        float usable = pageW - 2 * margin;
        float scale = usable / tableW;
        for (int i = 0; i < nCols; i++) colW[i] *= scale;
        tableW = usable;

        float rowH = 22f;
        float headH1 = 18f;
        float headH2 = 14f;
        float headerBlock = 118f; // school header + title

        try (PDDocument doc = new PDDocument()) {
            PDImageXObject logo = loadFadedLogo(doc, 0.14f);

            // Rows per page after first (header on every page for table headers)
            float tableTopFirst = pageH - margin - headerBlock;
            float firstBody = tableTopFirst - headH1 - headH2 - margin - 90f; // leave room for stats/sigs on last
            int rppFirst = Math.max(1, (int) (firstBody / rowH));
            float tableTopNext = pageH - margin - 40f;
            int rppNext = Math.max(1, (int) ((tableTopNext - headH1 - headH2 - margin - 40f) / rowH));

            int totalData = rows.size() + 1; // + class average
            int pageCount = 1;
            int remaining = totalData - rppFirst;
            while (remaining > 0) {
                pageCount++;
                remaining -= rppNext;
            }

            int rowIdx = 0;
            for (int page = 1; page <= pageCount; page++) {
                PDPage pd = new PDPage(new PDRectangle(pageW, pageH));
                doc.addPage(pd);
                try (PDPageContentStream cs = new PDPageContentStream(doc, pd)) {
                    float y;
                    if (page == 1) {
                        y = drawSchoolHeader(cs, logo, pageW, pageH, margin, examLabel);
                        y = drawTitle(cs, pageW, y, className);
                    } else {
                        y = pageH - margin - 16f;
                        centered(cs, PDType1Font.HELVETICA_BOLD, 11,
                                "Class: " + className + " - Marks Report (cont.)",
                                pageW / 2f, y, BLACK);
                        y -= 18f;
                    }

                    float tableTop = y;
                    drawTwoRowHeaders(cs, subjects, colW, margin, tableTop, headH1, headH2);
                    y = tableTop - headH1 - headH2;

                    int capacity = (page == 1) ? rppFirst : rppNext;
                    // On last page reserve space for stats + signatures
                    if (page == pageCount) capacity = Math.max(1, capacity - 2);

                    int drawn = 0;
                    while (rowIdx < totalData && drawn < capacity) {
                        if (rowIdx < rows.size()) {
                            drawStudentRow(cs, rows.get(rowIdx), subjects, fulls,
                                    colW, margin, y, rowH, rowIdx);
                        } else {
                            drawAverageRow(cs, rows, subjects, fulls, colW, margin, y, rowH);
                        }
                        y -= rowH;
                        rowIdx++;
                        drawn++;
                    }

                    if (page == pageCount) {
                        y -= 16f;
                        drawStats(cs, pageW, y, rows);
                        y -= 36f;
                        if (y < margin + 28f) {
                            // signatures need more room — they go on this page near bottom
                            y = margin + 28f;
                        }
                        drawSignatures(cs, pageW, margin, y, className);
                    }

                    // Footer page number
                    cs.setNonStrokingColor(DARK[0], DARK[1], DARK[2]);
                    String pg = "Page " + page + " of " + pageCount;
                    float ptw = stringWidth(PDType1Font.HELVETICA, 8, pg);
                    text(cs, PDType1Font.HELVETICA, 8, pg, pageW - margin - ptw, 12f);
                }
            }
            doc.save(file);
        }
        return file;
    }

    // ── Header ────────────────────────────────────────────────────────────────

    private static float drawSchoolHeader(PDPageContentStream cs, PDImageXObject logo,
                                          float pageW, float pageH, float margin,
                                          String examLabel) throws Exception {
        float y = pageH - margin - 8f;

        // Watermark logo centered behind text
        if (logo != null) {
            float lw = 110f, lh = 110f;
            float lx = (pageW - lw) / 2f;
            float ly = y - 90f;
            PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
            gs.setNonStrokingAlphaConstant(0.14f);
            cs.saveGraphicsState();
            cs.setGraphicsStateParameters(gs);
            cs.drawImage(logo, lx, ly, lw, lh);
            cs.restoreGraphicsState();
        }

        centered(cs, PDType1Font.HELVETICA_BOLD, 20, Config.SCHOOL_NAME,
                pageW / 2f, y, BLACK);
        y -= 18f;

        if (examLabel != null && !examLabel.isBlank()) {
            centered(cs, PDType1Font.HELVETICA_BOLD, 14, examLabel.trim(),
                    pageW / 2f, y, DARK);
            y -= 16f;
        }

        centered(cs, PDType1Font.HELVETICA, 11, "KANCHAN-3, HARAIYA, RUPANDEHI",
                pageW / 2f, y, DARK);
        y -= 14f;

        centered(cs, PDType1Font.HELVETICA, 10, "Generated on: " + formatNepaliBsDateNow(),
                pageW / 2f, y, DARK);
        y -= 18f;
        return y;
    }

    private static float drawTitle(PDPageContentStream cs, float pageW, float y, String className)
            throws Exception {
        centered(cs, PDType1Font.HELVETICA_BOLD, 16,
                "Class: " + className + " - Marks Report", pageW / 2f, y, BLACK);
        return y - 16f;
    }

    // ── Table ─────────────────────────────────────────────────────────────────

    private static void drawTwoRowHeaders(PDPageContentStream cs, List<String> subjects,
                                          float[] colW, float x0, float top,
                                          float h1, float h2) throws Exception {
        int nSubj = subjects == null ? 0 : subjects.size();
        float tableW = sum(colW);

        // Backgrounds
        fill(cs, HDR_BG, x0, top - h1 - h2, tableW, h1 + h2);
        strokeRect(cs, x0, top - h1 - h2, tableW, h1 + h2);

        float x = x0;
        // Roll + Name (rowspan 2)
        drawHeaderCell(cs, "Roll No", x, top - h1 - h2, colW[0], h1 + h2);
        x += colW[0];
        drawHeaderCell(cs, "Name", x, top - h1 - h2, colW[1], h1 + h2);
        x += colW[1];

        // Subjects (colspan 4 each) on top row
        float subX = x;
        for (int s = 0; s < nSubj; s++) {
            float sw = colW[2 + s * 4] + colW[3 + s * 4] + colW[4 + s * 4] + colW[5 + s * 4];
            drawHeaderCell(cs, normalizeSubject(subjects.get(s)), subX, top - h1, sw, h1);
            subX += sw;
        }

        // Grand Total … Remarks (rowspan 2)
        float rightX = x0 + colW[0] + colW[1];
        for (int s = 0; s < nSubj; s++) rightX += colW[2 + s * 4] + colW[3 + s * 4]
                + colW[4 + s * 4] + colW[5 + s * 4];
        String[] rights = {"Grand Total", "Percentage", "GPA", "Rank", "Remarks"};
        for (int i = 0; i < 5; i++) {
            int ci = colW.length - 5 + i;
            drawHeaderCell(cs, rights[i], rightX, top - h1 - h2, colW[ci], h1 + h2);
            rightX += colW[ci];
        }

        // Second header row: TH PR Tot Sts
        float x2 = x0 + colW[0] + colW[1];
        String[] sub = {"TH", "PR", "Tot", "Sts"};
        for (int s = 0; s < nSubj; s++) {
            for (int k = 0; k < 4; k++) {
                int ci = 2 + s * 4 + k;
                drawHeaderCell(cs, sub[k], x2, top - h1 - h2, colW[ci], h2);
                x2 += colW[ci];
            }
        }
    }

    private static void drawHeaderCell(PDPageContentStream cs, String text,
                                       float x, float y, float w, float h) throws Exception {
        strokeRect(cs, x, y, w, h);
        float fs = Math.min(7.5f, Math.max(5.5f, w / Math.max(text.length(), 1) * 1.1f));
        float tw = stringWidth(PDType1Font.HELVETICA_BOLD, fs, text);
        text(cs, PDType1Font.HELVETICA_BOLD, fs, text,
                x + Math.max(1, (w - tw) / 2f), y + h / 2f - fs * 0.35f);
    }

    private static void drawStudentRow(PDPageContentStream cs, StudentRep r,
                                       List<String> subjects, Map<String, SubjectFull> fulls,
                                       float[] colW, float x0, float top, float h, int idx)
            throws Exception {
        float tableW = sum(colW);
        if (idx % 2 == 1) fill(cs, new float[]{0.97f, 0.97f, 0.97f}, x0, top - h, tableW, h);
        strokeRect(cs, x0, top - h, tableW, h);

        float x = x0;
        int c = 0;
        cellText(cs, str(r.roll), x, top - h, colW[c], h, false, false, true); x += colW[c++];
        cellText(cs, str(r.name), x, top - h, colW[c], h, false, false, false); x += colW[c++];

        for (String subj : subjects) {
            SubjectMark m = r.marks.get(subj);
            SubjectFull f = fulls.get(subj);
            long th = m != null ? m.theory : 0;
            long pr = m != null ? m.practical : 0;
            long thFull = f != null ? f.theoryFull : 0;
            long prFull = f != null ? f.practicalFull : 0;
            boolean passed = ReportCalc.isSubjectPassed(f, th, pr);
            boolean thFail = !passed && f != null && thFull > 0 && th < f.theoryPass;
            boolean prFail = !passed && f != null && prFull > 0 && pr < f.practicalPass;
            boolean fail = !passed && !(m != null && ReportCalc.isAbsent(f, m));

            cellText(cs, androidMarkWithGrade(th, thFull), x, top - h, colW[c], h, thFail, true, true);
            x += colW[c++];
            cellText(cs, prFull > 0 ? androidMarkWithGrade(pr, prFull) : "-", x, top - h, colW[c], h, prFail, true, true);
            x += colW[c++];
            cellText(cs, androidMarkWithGrade(th + pr, thFull + prFull), x, top - h, colW[c], h, fail, true, true);
            x += colW[c++];
            cellText(cs, statusCell(f, m, th, pr), x, top - h, colW[c], h, fail, true, true);
            x += colW[c++];
        }

        String rankText = r.overallPassed && !r.absent && r.rank > 0 ? String.valueOf(r.rank) : "-";
        String remarks = r.absent ? "Abs" : (r.overallPassed ? "P" : "F");
        boolean remFail = !r.overallPassed && !r.absent;

        cellText(cs, String.valueOf(r.grandTotal), x, top - h, colW[c], h, false, false, true); x += colW[c++];
        cellText(cs, String.format(Locale.US, "%.2f", r.percentage), x, top - h, colW[c], h, false, false, true); x += colW[c++];
        cellText(cs, String.format(Locale.US, "%.2f", r.gpa), x, top - h, colW[c], h, false, false, true); x += colW[c++];
        cellText(cs, rankText, x, top - h, colW[c], h, false, false, true); x += colW[c++];
        cellText(cs, remarks, x, top - h, colW[c], h, remFail, true, true);
    }

    private static void drawAverageRow(PDPageContentStream cs, List<StudentRep> rows,
                                       List<String> subjects, Map<String, SubjectFull> fulls,
                                       float[] colW, float x0, float top, float h) throws Exception {
        float tableW = sum(colW);
        fill(cs, AVG_BG, x0, top - h, tableW, h);
        strokeRect(cs, x0, top - h, tableW, h);

        float x = x0;
        // Roll+Name merged visually
        float labelW = colW[0] + colW[1];
        cellText(cs, "Class Average", x, top - h, labelW, h, false, true, true);
        x += labelW;
        int c = 2;

        for (String subj : subjects) {
            long n = 0, thSum = 0, prSum = 0, totSum = 0;
            long full = 0;
            SubjectFull f = fulls.get(subj);
            if (f != null) full = f.theoryFull + f.practicalFull;
            for (StudentRep r : rows) {
                SubjectMark m = r.marks.get(subj);
                if (m != null && m.hasRecord) {
                    n++;
                    thSum += m.theory;
                    prSum += m.practical;
                    totSum += m.theory + m.practical;
                }
            }
            if (n == 0) {
                for (int k = 0; k < 4; k++) {
                    cellText(cs, "-", x, top - h, colW[c], h, false, true, true);
                    x += colW[c++];
                }
            } else {
                double avgTot = totSum / (double) n;
                String pct = full > 0
                        ? String.format(Locale.US, "%.1f%%", avgTot * 100.0 / full) : "-";
                cellText(cs, fmt1(thSum / (double) n), x, top - h, colW[c], h, false, true, true); x += colW[c++];
                cellText(cs, fmt1(prSum / (double) n), x, top - h, colW[c], h, false, true, true); x += colW[c++];
                cellText(cs, fmt1(avgTot), x, top - h, colW[c], h, false, true, true); x += colW[c++];
                cellText(cs, pct, x, top - h, colW[c], h, false, true, true); x += colW[c++];
            }
        }

        double avgGrand = 0, avgPct = 0, avgGpa = 0;
        int gpaN = 0;
        if (!rows.isEmpty()) {
            for (StudentRep r : rows) {
                avgGrand += r.grandTotal;
                avgPct += r.percentage;
                if (r.overallPassed && !r.absent) {
                    avgGpa += r.gpa;
                    gpaN++;
                }
            }
            avgGrand /= rows.size();
            avgPct /= rows.size();
            if (gpaN > 0) avgGpa /= gpaN;
        }
        cellText(cs, rows.isEmpty() ? "-" : fmt1(avgGrand), x, top - h, colW[c], h, false, true, true); x += colW[c++];
        cellText(cs, rows.isEmpty() ? "-" : String.format(Locale.US, "%.2f", avgPct), x, top - h, colW[c], h, false, true, true); x += colW[c++];
        cellText(cs, gpaN > 0 ? String.format(Locale.US, "%.2f", avgGpa) : "-", x, top - h, colW[c], h, false, true, true); x += colW[c++];
        cellText(cs, "-", x, top - h, colW[c], h, false, true, true); x += colW[c++];
        cellText(cs, "-", x, top - h, colW[c], h, false, true, true);
    }

    // ── Stats + signatures ────────────────────────────────────────────────────

    private static void drawStats(PDPageContentStream cs, float pageW, float y, List<StudentRep> rows)
            throws Exception {
        int total = rows.size(), passed = 0, failed = 0, absent = 0;
        for (StudentRep r : rows) {
            if (r.absent) absent++;
            else if (r.overallPassed) passed++;
            else failed++;
        }
        String stats = "Total Students: " + total
                + " | Passed: " + passed
                + " | Failed: " + failed
                + " | Absent: " + absent;
        centered(cs, PDType1Font.HELVETICA_BOLD, 10, stats, pageW / 2f, y, BLACK);
    }

    private static void drawSignatures(PDPageContentStream cs, float pageW, float margin,
                                       float y, String className) throws Exception {
        String[] labels = {
                "Class Teacher: ______________________",
                "Coordinator: " + coordinatorForClass(className),
                "Exam Coordinator: " + EXAM_COORD,
                "Principal: " + PRINCIPAL
        };
        float sigW = (pageW - 2 * margin) / 4f;
        for (int i = 0; i < 4; i++) {
            float cx = margin + sigW * i + sigW / 2f;
            // wrap long coordinator lines
            String lab = labels[i];
            float fs = 9f;
            float tw = stringWidth(PDType1Font.HELVETICA_BOLD, fs, lab);
            if (tw > sigW - 8) fs = 7.5f;
            float tw2 = stringWidth(PDType1Font.HELVETICA_BOLD, fs, lab);
            text(cs, PDType1Font.HELVETICA_BOLD, fs, lab, cx - tw2 / 2f, y);
        }
    }

    // ── Cell helpers ──────────────────────────────────────────────────────────

    private static void cellText(PDPageContentStream cs, String value,
                                 float x, float y, float w, float h,
                                 boolean fail, boolean bold, boolean center) throws Exception {
        if (fail) fill(cs, FAIL_BG, x, y, w, h);
        strokeRect(cs, x, y, w, h);

        String raw = value == null ? "" : value;
        // Support Android multi-line "mark\ngrade"
        String[] lines = raw.split("\n", 2);
        PDType1Font font = bold ? PDType1Font.HELVETICA_BOLD : PDType1Font.HELVETICA;
        float fs = lines.length > 1 ? 6.2f : 7f;
        if (w < 28) fs = Math.min(fs, 5.8f);

        cs.setNonStrokingColor(BLACK[0], BLACK[1], BLACK[2]);
        if (lines.length == 1) {
            String s = ellipsize(font, fs, lines[0], w - 3);
            float tw = stringWidth(font, fs, s);
            float tx = center ? x + (w - tw) / 2f : x + 2f;
            text(cs, font, fs, s, Math.max(x + 1, tx), y + h / 2f - fs * 0.35f);
        } else {
            String s0 = ellipsize(font, fs, lines[0], w - 3);
            String s1 = ellipsize(font, fs, lines[1], w - 3);
            float tw0 = stringWidth(font, fs, s0);
            float tw1 = stringWidth(font, fs, s1);
            float tx0 = center ? x + (w - tw0) / 2f : x + 2f;
            float tx1 = center ? x + (w - tw1) / 2f : x + 2f;
            text(cs, font, fs, s0, Math.max(x + 1, tx0), y + h / 2f + 2f);
            text(cs, font, fs, s1, Math.max(x + 1, tx1), y + h / 2f - fs - 0.5f);
        }
    }

    private static String androidMarkWithGrade(long mark, long fullMark) {
        if (fullMark <= 0) return String.valueOf(mark);
        return mark + "\n" + ReportCalc.gradeFromPercent(mark * 100.0 / fullMark);
    }

    private static String statusCell(SubjectFull f, SubjectMark m, long th, long pr) {
        if (m == null || !m.hasRecord) return "–";
        if (ReportCalc.isAbsent(f, m)) return "ABS";
        if (!ReportCalc.isSubjectPassed(f, th, pr)) return "F";
        return "P " + String.format(Locale.US, "%.2f", ReportCalc.subjectGpa(f, th, pr));
    }

    // ── Drawing primitives ────────────────────────────────────────────────────

    private static void fill(PDPageContentStream cs, float[] rgb,
                             float x, float y, float w, float h) throws Exception {
        cs.setNonStrokingColor(rgb[0], rgb[1], rgb[2]);
        cs.addRect(x, y, w, h);
        cs.fill();
        cs.setNonStrokingColor(BLACK[0], BLACK[1], BLACK[2]);
    }

    private static void strokeRect(PDPageContentStream cs, float x, float y, float w, float h)
            throws Exception {
        cs.setStrokingColor(BORDER[0], BORDER[1], BORDER[2]);
        cs.setLineWidth(0.4f);
        cs.addRect(x, y, w, h);
        cs.stroke();
    }

    private static void text(PDPageContentStream cs, PDType1Font font, float size,
                             String s, float x, float y) throws Exception {
        if (s == null || s.isEmpty()) return;
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(safeWinAnsi(s));
        cs.endText();
    }

    private static void centered(PDPageContentStream cs, PDType1Font font, float size,
                                 String s, float cx, float y, float[] rgb) throws Exception {
        cs.setNonStrokingColor(rgb[0], rgb[1], rgb[2]);
        String t = safeWinAnsi(s);
        float tw = stringWidth(font, size, t);
        text(cs, font, size, t, cx - tw / 2f, y);
    }

    private static float stringWidth(PDType1Font font, float size, String s) {
        try { return font.getStringWidth(safeWinAnsi(s)) / 1000f * size; }
        catch (Exception e) { return s.length() * size * 0.5f; }
    }

    private static String ellipsize(PDType1Font font, float size, String s, float maxW) {
        if (s == null) return "";
        String t = safeWinAnsi(s);
        if (stringWidth(font, size, t) <= maxW) return t;
        while (t.length() > 1 && stringWidth(font, size, t + "...") > maxW)
            t = t.substring(0, t.length() - 1);
        return t + "...";
    }

    private static String safeWinAnsi(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c == '\n' || c == '\r') continue;
            if (c < 32) continue;
            // Helvetica WinAnsi-ish: keep basic Latin + Latin-1
            if (c <= 255) sb.append(c);
            else sb.append('?');
        }
        return sb.toString();
    }

    // ── Logo ──────────────────────────────────────────────────────────────────

    private static PDImageXObject loadFadedLogo(PDDocument doc, float alpha) {
        try (InputStream in = App.class.getResourceAsStream("/logo_school.png")) {
            if (in == null) return null;
            BufferedImage src = ImageIO.read(in);
            if (src == null) return null;
            BufferedImage faded = new BufferedImage(src.getWidth(), src.getHeight(),
                    BufferedImage.TYPE_INT_ARGB);
            int aScale = Math.max(1, Math.min(255, Math.round(255f * alpha)));
            for (int yy = 0; yy < src.getHeight(); yy++) {
                for (int xx = 0; xx < src.getWidth(); xx++) {
                    int p = src.getRGB(xx, yy);
                    int a = (p >>> 24) & 0xFF;
                    if (a == 0) {
                        faded.setRGB(xx, yy, 0);
                        continue;
                    }
                    a = (a * aScale) / 255;
                    faded.setRGB(xx, yy, (a << 24) | (p & 0x00FFFFFF));
                }
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(faded, "png", bos);
            // Also apply PDF graphics-state alpha when drawing; premultiplied PNG is enough.
            return PDImageXObject.createFromByteArray(doc, bos.toByteArray(), "logo");
        } catch (Exception e) {
            return null;
        }
    }

    // ── Domain helpers ────────────────────────────────────────────────────────

    static String formatNepaliBsDateNow() {
        Calendar now = Calendar.getInstance();
        int adY = now.get(Calendar.YEAR);
        int adM = now.get(Calendar.MONTH) + 1;
        int adD = now.get(Calendar.DAY_OF_MONTH);
        int[] bs = NepaliDateConverter.adToBS(adY, adM, adD);
        int bsY = bs[0], bsM = bs[1], bsD = bs[2];
        String month = (bsM >= 1 && bsM <= 12) ? BS_MONTH_EN[bsM - 1] : "";
        return String.format(Locale.US, "%d %s %d B.S.", bsD, month, bsY);
    }

    static String coordinatorForClass(String className) {
        if (className == null || className.isBlank()) return COORD_FALLBACK;
        String c = className.trim().toLowerCase(Locale.ROOT);
        boolean tech = c.contains("tech") || c.contains("technical")
                || c.contains("vocational") || c.contains("tic");
        int grade = extractClassGrade(c);
        if (grade >= 1 && grade <= 5) return COORD_BHARAT;
        if (grade >= 6 && grade <= 8) return COORD_CHABILAL;
        if (grade == 9 || grade == 10) return tech ? COORD_DURGA : COORD_PARSU;
        return COORD_FALLBACK;
    }

    private static int extractClassGrade(String classLower) {
        if (classLower == null) return -1;
        for (int g = 12; g >= 1; g--) {
            String token = String.valueOf(g);
            int idx = classLower.indexOf(token);
            while (idx >= 0) {
                boolean leftOk = idx == 0 || !Character.isDigit(classLower.charAt(idx - 1));
                int end = idx + token.length();
                boolean rightOk = end >= classLower.length()
                        || !Character.isDigit(classLower.charAt(end));
                if (leftOk && rightOk) return g;
                idx = classLower.indexOf(token, idx + 1);
            }
        }
        return -1;
    }

    private static String normalizeSubject(String s) {
        if (s == null) return "";
        String t = s.trim();
        // short display like Android normalizeSubjectName — keep as-is if short
        return t.length() > 18 ? t.substring(0, 16) + "…" : t;
    }

    private static String fmt1(double v) {
        return String.format(Locale.US, "%.1f", v);
    }

    private static String str(String s) {
        return s == null || s.isBlank() ? "-" : s;
    }

    private static String safeFile(String s) {
        return s == null ? "class" : s.replaceAll("[^\\w\\-]+", "_");
    }

    private static float sum(float[] w) {
        float s = 0; for (float v : w) s += v; return s;
    }
}
