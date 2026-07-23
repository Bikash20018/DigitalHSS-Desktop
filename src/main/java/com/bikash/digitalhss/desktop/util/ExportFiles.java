package com.bikash.digitalhss.desktop.util;

import com.bikash.digitalhss.desktop.App;
import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.NepaliDateConverter;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Desktop export helpers — A3-landscape PDF ledger and UTF-8 CSV.
 *
 * ─── Font strategy ───────────────────────────────────────────────────────────
 * PDType1Font.HELVETICA only covers Latin-1/WinAnsi; Devanagari (Nepali) chars
 * are silently dropped, producing blank cells.  We load Utsaah (Windows 10+
 * built-in — covers both Latin and Devanagari) as a PDType0Font (full Unicode,
 * glyph-subsetting).  Falls back through Mangal → Kokila → Helvetica.
 *
 * ─── PDF visual design ───────────────────────────────────────────────────────
 *   • Branded header band  — school logo + name + exam label
 *   • Navy table-header row with white bold text
 *   • Alternating ivory/white data rows
 *   • PASS → green cell · FAIL/NG/ABS → red cell
 *   • Footer: school name · generated date · Page X of Y
 */
public final class ExportFiles {
    private ExportFiles() {}

    // ──────────────────────────────────────────────────────────────────────────
    //  Font loading
    // ──────────────────────────────────────────────────────────────────────────

    static final class FontPair {
        final PDFont regular;
        final PDFont bold;
        FontPair(PDFont r, PDFont b) { this.regular = r; this.bold = b; }
        PDFont get(boolean bold) { return bold ? this.bold : this.regular; }
    }

    private static final String[][] FONT_CANDIDATES = {
        { "utsaah.ttf",  "utsaahb.ttf"  },
        { "mangal.ttf",  "mangalb.ttf"  },
        { "kokila.ttf",  "kokilab.ttf"  },
    };

    static FontPair loadFonts(PDDocument doc) {
        String winRoot = System.getenv("SystemRoot");
        if (winRoot != null) {
            File fontsDir = new File(winRoot, "Fonts");
            for (String[] pair : FONT_CANDIDATES) {
                File fr = new File(fontsDir, pair[0]);
                File fb = new File(fontsDir, pair[1]);
                if (fr.exists() && fb.exists()) {
                    try (FileInputStream r = new FileInputStream(fr);
                         FileInputStream b = new FileInputStream(fb)) {
                        PDFont rf = PDType0Font.load(doc, r, true);
                        PDFont bf = PDType0Font.load(doc, b, true);
                        return new FontPair(rf, bf);
                    } catch (IOException ignored) {}
                }
            }
        }
        return new FontPair(PDType1Font.HELVETICA, PDType1Font.HELVETICA_BOLD);
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Public API
    // ──────────────────────────────────────────────────────────────────────────

    public static File saveCsv(Window owner, String baseName,
                               List<String> headers, List<List<String>> rows)
            throws Exception {
        File file = choose(owner, baseName, "Excel CSV", "*.csv");
        if (file == null) return null;
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write("﻿".getBytes(StandardCharsets.UTF_8)); // BOM
            writeCsvLine(out, headers);
            for (List<String> row : rows) writeCsvLine(out, row);
        }
        return file;
    }

    public static File savePdf(Window owner, String baseName, String title, String subtitle,
                               List<String> headers, List<List<String>> rows) throws Exception {
        File file = choose(owner, baseName, "PDF", "*.pdf");
        if (file == null) return null;
        try (PDDocument doc = new PDDocument()) {
            FontPair fonts = loadFonts(doc);
            writePdf(doc, fonts, title, subtitle, headers, rows);
            doc.save(file);
        }
        return file;
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  PDF layout constants
    // ──────────────────────────────────────────────────────────────────────────

    // A3 landscape
    private static final float PW = PDRectangle.A3.getHeight();  // ≈ 1190 pt
    private static final float PH = PDRectangle.A3.getWidth();   // ≈  841 pt

    private static final float MARGIN   = 28f;
    private static final float HDR_H    = 82f;   // branded header band
    private static final float COL_H    = 22f;   // table column-header row
    private static final float ROW_H    = 19f;   // data row
    private static final float FOOT_H   = 18f;   // footer area
    private static final float GAP      =  5f;   // gap between header band and table

    // Brand colours  (PDFBox uses 0-255 int RGB)
    private static final int[] C_BRAND   = {21,  101, 192};  // #1565C0
    private static final int[] C_HDR_ROW = {13,   71, 161};  // #0D47A1
    private static final int[] C_ROW_ALT = {245, 248, 255};  // very pale blue
    private static final int[] C_PASS_BG = {200, 240, 210};  // soft green
    private static final int[] C_PASS_TX = { 27, 94,  32};   // dark green
    private static final int[] C_FAIL_BG = {255, 220, 220};  // soft red
    private static final int[] C_FAIL_TX = {183,  28,  28};  // dark red
    private static final int[] C_ABS_BG  = {255, 248, 210};  // soft amber
    private static final int[] C_ABS_TX  = {230, 100,   0};  // amber text
    private static final int[] C_BORDER  = {210, 220, 238};  // pale blue-grey border
    private static final int[] C_FOOT    = {140, 155, 175};  // muted footer text
    private static final int[] C_WHITE   = {255, 255, 255};
    private static final int[] C_TEXT    = { 22,  36,  56};  // near-black body text

    // BS Nepali date array (ported from LedgerPdfExport)
    private static final String[] BS_MONTH_EN = {
            "Baisakh", "Jestha", "Asar", "Shrawan", "Bhadra", "Ashwin",
            "Kartik", "Mangsir", "Poush", "Magh", "Falgun", "Chaitra"
    };

    private static String formatNepaliBsDateNow() {
        Calendar now = Calendar.getInstance();
        int adY = now.get(Calendar.YEAR);
        int adM = now.get(Calendar.MONTH) + 1;
        int adD = now.get(Calendar.DAY_OF_MONTH);
        int[] bs = NepaliDateConverter.adToBS(adY, adM, adD);
        int bsY = bs[0], bsM = bs[1], bsD = bs[2];
        String month = (bsM >= 1 && bsM <= 12) ? BS_MONTH_EN[bsM - 1] : "";
        return String.format(Locale.US, "%d %s %d B.S.", bsD, month, bsY);
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  PDF writing
    // ──────────────────────────────────────────────────────────────────────────

    private static void writePdf(PDDocument doc, FontPair fonts, String title, String subtitle,
                                 List<String> headers, List<List<String>> rows) throws Exception {
        float usableW    = PW - 2 * MARGIN;
        float tableTop   = PH - MARGIN - HDR_H - GAP;        // y of table header row (top edge)
        float usableRows = tableTop - COL_H - FOOT_H - MARGIN;
        int   rpp        = Math.max(1, (int) (usableRows / ROW_H));
        int   totalPages = (rows.isEmpty()) ? 1 : (int) Math.ceil((double) rows.size() / rpp);

        float[] widths = columnWidths(headers, rows, usableW);

        // Load logo once
        byte[] logoBytes = logoBytes();

        int rowIdx = 0;
        for (int page = 1; page <= Math.max(totalPages, 1); page++) {
            PDPage p = new PDPage(new PDRectangle(PW, PH));
            doc.addPage(p);
            try (PDPageContentStream cs = new PDPageContentStream(doc, p)) {
                drawHeaderBand(doc, cs, fonts, logoBytes, title, subtitle);
                float y = tableTop;
                drawColumnHeaders(cs, fonts, headers, widths, y);
                y -= COL_H;
                int drawn = 0;
                while (rowIdx < rows.size() && drawn < rpp) {
                    drawDataRow(cs, fonts, rows.get(rowIdx), headers, widths, y, rowIdx);
                    y -= ROW_H;
                    rowIdx++;
                    drawn++;
                }
                drawFooter(cs, fonts, page, totalPages, rows.size());
            }
        }
    }

    // ── Branded header band ───────────────────────────────────────────────────

    private static void drawHeaderBand(PDDocument doc, PDPageContentStream cs, FontPair fonts,
                                       byte[] logoBytes, String title, String subtitle)
            throws Exception {
        float bandY = PH - HDR_H;  // top of band

        // Blue background
        fill(cs, C_BRAND, 0, bandY, PW, HDR_H);

        // Subtle inner shadow line at bottom of band
        cs.setStrokingColor(0f / 255, 50f / 255, 130f / 255);
        cs.setLineWidth(1.2f);
        cs.moveTo(0, bandY);
        cs.lineTo(PW, bandY);
        cs.stroke();

        // School logo (left side of band) - faded watermark
        if (logoBytes != null) {
            try {
                PDImageXObject logo = PDImageXObject.createFromByteArray(doc, logoBytes, "logo");
                float lsize = 58f;
                float lx = MARGIN;
                float ly = bandY + (HDR_H - lsize) / 2f;
                PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
                gs.setNonStrokingAlphaConstant(0.14f);
                cs.saveGraphicsState();
                cs.setGraphicsStateParameters(gs);
                cs.drawImage(logo, lx, ly, lsize, lsize);
                cs.restoreGraphicsState();
            } catch (Exception ignored) {}
        }

        // Vertical separator after logo area
        cs.setNonStrokingColor(1f, 1f, 1f);  // white
        cs.addRect(MARGIN + 66, bandY + 14, 1, HDR_H - 28);
        cs.fill();

        float cx = MARGIN + 76;   // text area starts here

        // School name (large, white, bold)
        String school = Config.SCHOOL_NAME;
        float schoolSize = 17f;
        textWh(cs, fonts, school, cx + usableTextW(cs, fonts, school, schoolSize) / 2,
               bandY + HDR_H - 22, schoolSize, true);

        // Title (medium, white)
        float titleSize = 12.5f;
        textWh(cs, fonts, title,
               cx + usableTextW(cs, fonts, title, titleSize) / 2,
               bandY + HDR_H - 44, titleSize, true);

        // Subtitle / exam label
        if (subtitle != null && !subtitle.isBlank()) {
            float subSize = 10f;
            textWh(cs, fonts, subtitle,
                   cx + usableTextW(cs, fonts, subtitle, subSize) / 2,
                   bandY + HDR_H - 60, subSize, false);
        }

        // Date stamp (right side, white, small) - BS format to match Android/ledger
        String bsDate = formatNepaliBsDateNow();
        float dateSize = 9f;
        float dateTW   = tw(fonts.regular, bsDate, dateSize);
        textWh(cs, fonts, bsDate, PW - MARGIN - dateTW, bandY + 10, dateSize, false);
    }

    /** Center-of-text-block helper (returns half-width for rough centering on left-aligned calls). */
    private static float usableTextW(PDPageContentStream cs, FontPair fonts, String s, float size) {
        return tw(fonts.bold, s, size) / 2f;  // returns actual half-width
    }

    // ── Column header row ─────────────────────────────────────────────────────

    private static void drawColumnHeaders(PDPageContentStream cs, FontPair fonts,
                                          List<String> headers, float[] widths, float y)
            throws Exception {
        // Navy background
        fill(cs, C_HDR_ROW, MARGIN, y - COL_H, sum(widths), COL_H);

        // White bold text, centered in each cell
        cs.setNonStrokingColor(C_WHITE[0] / 255f, C_WHITE[1] / 255f, C_WHITE[2] / 255f);
        float x = MARGIN;
        for (int i = 0; i < headers.size(); i++) {
            String hdr = headers.get(i);
            float cw  = widths[i];
            float fs  = Math.min(8.5f, Math.max(5.5f, cw / Math.max(hdr.length(), 1) * 1.35f));
            String s  = safeText(hdr, fonts.bold);
            float tx  = x + (cw - tw(fonts.bold, s, fs)) / 2f;
            drawText(cs, fonts.bold, s, Math.max(x + 1, tx), y - COL_H + 7f, fs);
            x += cw;
        }
        cs.setNonStrokingColor(C_TEXT[0] / 255f, C_TEXT[1] / 255f, C_TEXT[2] / 255f);
    }

    // ── Data rows ─────────────────────────────────────────────────────────────

    private static void drawDataRow(PDPageContentStream cs, FontPair fonts, List<String> row,
                                    List<String> headers, float[] widths, float y, int rowIdx)
            throws Exception {
        // Alternating row background
        if (rowIdx % 2 == 1) fill(cs, C_ROW_ALT, MARGIN, y - ROW_H, sum(widths), ROW_H);

        // Thin horizontal divider
        cs.setStrokingColor(C_BORDER[0] / 255f, C_BORDER[1] / 255f, C_BORDER[2] / 255f);
        cs.setLineWidth(0.3f);
        cs.moveTo(MARGIN, y - ROW_H);
        cs.lineTo(MARGIN + sum(widths), y - ROW_H);
        cs.stroke();

        float x  = MARGIN;
        int  col = 0;
        for (int i = 0; i < widths.length; i++) {
            String raw  = (i < row.size()) ? row.get(i) : "";
            String val  = raw == null ? "" : raw;
            float cw    = widths[i];
            float fs    = 8f;

            // Per-cell colour decoration
            int[] bg  = cellBg(val);
            int[] fg  = cellFg(val);
            if (bg != null) fill(cs, bg, x, y - ROW_H, cw, ROW_H);

            // Determine font: bold for name column (2nd col), normal otherwise
            boolean bold = (col == 1);
            PDFont  font = fonts.get(bold);
            String  safe = safeText(val, font);
            String  ell  = ellipsize(safe, font, fs, cw - 4);

            // Alignment: left for first 2 cols (roll/name), center otherwise
            float tx = (col < 2)
                    ? (x + 2f)
                    : (x + (cw - tw(font, ell, fs)) / 2f);

            if (fg != null) cs.setNonStrokingColor(fg[0] / 255f, fg[1] / 255f, fg[2] / 255f);
            else            cs.setNonStrokingColor(C_TEXT[0] / 255f, C_TEXT[1] / 255f, C_TEXT[2] / 255f);

            drawText(cs, font, ell, Math.max(x + 2, tx), y - ROW_H + 5.5f, fs);

            x += cw;
            col++;
        }
        cs.setNonStrokingColor(C_TEXT[0] / 255f, C_TEXT[1] / 255f, C_TEXT[2] / 255f);
    }

    // ── Footer ────────────────────────────────────────────────────────────────

    private static void drawFooter(PDPageContentStream cs, FontPair fonts,
                                   int page, int totalPages, int totalRows)
            throws Exception {
        float fy = MARGIN - 2f;

        // Thin top rule for footer
        cs.setStrokingColor(C_BORDER[0] / 255f, C_BORDER[1] / 255f, C_BORDER[2] / 255f);
        cs.setLineWidth(0.4f);
        cs.moveTo(MARGIN, fy + FOOT_H);
        cs.lineTo(PW - MARGIN, fy + FOOT_H);
        cs.stroke();

        float fs = 7.5f;
        cs.setNonStrokingColor(C_FOOT[0] / 255f, C_FOOT[1] / 255f, C_FOOT[2] / 255f);

        // Left: school + app name
        drawText(cs, fonts.regular,
                Config.SCHOOL_NAME + "  ·  Generated by " + Config.APP_NAME,
                MARGIN, fy + 5, fs);

        // Center: total row count
        String mid = totalRows + " students";
        drawText(cs, fonts.regular, mid,
                PW / 2f - tw(fonts.regular, mid, fs) / 2f, fy + 5, fs);

        // Right: page indicator
        String pg = "Page " + page + " of " + totalPages;
        drawText(cs, fonts.regular, pg,
                PW - MARGIN - tw(fonts.regular, pg, fs), fy + 5, fs);
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Cell colour helpers
    // ──────────────────────────────────────────────────────────────────────────

    /** Background colour for a cell value; null = use default alternating colour. */
    private static int[] cellBg(String v) {
        if (v == null) return null;
        String t = v.trim();
        if ("PASS".equalsIgnoreCase(t) || t.toUpperCase().startsWith("P ")) return C_PASS_BG;
        if ("FAIL".equalsIgnoreCase(t) || "NG".equalsIgnoreCase(t)
                || "F".equalsIgnoreCase(t))                                  return C_FAIL_BG;
        if ("ABS".equalsIgnoreCase(t))                                        return C_ABS_BG;
        return null;
    }

    /** Foreground colour for a cell value; null = use default text colour. */
    private static int[] cellFg(String v) {
        if (v == null) return null;
        String t = v.trim();
        if ("PASS".equalsIgnoreCase(t) || t.toUpperCase().startsWith("P ")) return C_PASS_TX;
        if ("FAIL".equalsIgnoreCase(t) || "NG".equalsIgnoreCase(t)
                || "F".equalsIgnoreCase(t))                                  return C_FAIL_TX;
        if ("ABS".equalsIgnoreCase(t))                                        return C_ABS_TX;
        return null;
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Text + drawing primitives
    // ──────────────────────────────────────────────────────────────────────────

    /** Draw white text — used inside the blue header band. */
    private static void textWh(PDPageContentStream cs, FontPair fonts, String value,
                                float x, float y, float size, boolean bold) throws Exception {
        String s = safeText(value, fonts.get(bold));
        cs.setNonStrokingColor(1f, 1f, 1f);
        drawText(cs, fonts.get(bold), s, x, y, size);
    }

    private static void drawText(PDPageContentStream cs, PDFont font,
                                  String text, float x, float y, float size) throws Exception {
        if (text == null || text.isEmpty()) return;
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private static void fill(PDPageContentStream cs, int[] rgb,
                              float x, float y, float w, float h) throws Exception {
        cs.setNonStrokingColor(rgb[0] / 255f, rgb[1] / 255f, rgb[2] / 255f);
        cs.addRect(x, y, w, h);
        cs.fill();
    }

    private static float tw(PDFont font, String s, float size) {
        try { return font.getStringWidth(s) / 1000f * size; }
        catch (Exception e) { return s.length() * size * 0.5f; }
    }

    /** Strip characters un-encodable by the chosen font (Type1 fallback only). */
    private static String safeText(String value, PDFont font) {
        if (value == null) return "";
        String s = value.replace('\n', ' ').replace('\r', ' ')
                        .replace('–', '-').replace('—', '-')
                        .replace('·', '-').replace('•', '-');
        if (font instanceof PDType1Font t1) {
            StringBuilder sb = new StringBuilder(s.length());
            for (char c : s.toCharArray()) {
                try { t1.encode(String.valueOf(c)); sb.append(c); }
                catch (Exception ignored) { sb.append('?'); }
            }
            return sb.toString();
        }
        return s;
    }

    private static String ellipsize(String s, PDFont font, float size, float maxW) {
        try {
            if (tw(font, s, size) <= maxW) return s;
            String out = s;
            while (out.length() > 1 && tw(font, out + "…", size) > maxW)
                out = out.substring(0, out.length() - 1);
            return out + "…";
        } catch (Exception e) { return s; }
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Column widths
    // ──────────────────────────────────────────────────────────────────────────

    private static float[] columnWidths(List<String> headers, List<List<String>> rows,
                                        float total) {
        int n = Math.max(headers.size(), 1);
        float[] w = new float[n];

        // Seed from header lengths
        for (int i = 0; i < n; i++)
            w[i] = Math.min(26, Math.max(6, headers.get(i).length()));

        // Widen from data sample
        int sample = Math.min(rows.size(), 30);
        for (int r = 0; r < sample; r++) {
            List<String> row = rows.get(r);
            for (int i = 0; i < n && i < row.size(); i++) {
                String v = row.get(i);
                if (v != null) w[i] = Math.min(32, Math.max(w[i], v.length()));
            }
        }

        // Special: give 2nd column (Name) at least 2× the median weight
        if (n >= 2) w[1] = Math.max(w[1], avg(w) * 2.2f);

        float used  = sum(w);
        float scale = total / used;
        for (int i = 0; i < n; i++) w[i] *= scale;
        return w;
    }

    private static float avg(float[] w) {
        return sum(w) / w.length;
    }

    private static float sum(float[] w) {
        float s = 0; for (float v : w) s += v; return s;
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  Logo
    // ──────────────────────────────────────────────────────────────────────────

    private static byte[] logoBytes() {
        try (InputStream in = App.class.getResourceAsStream("/logo_school.png")) {
            if (in != null) return in.readAllBytes();
        } catch (Exception ignored) {}
        return null;
    }

    // ──────────────────────────────────────────────────────────────────────────
    //  CSV helpers
    // ──────────────────────────────────────────────────────────────────────────

    private static File choose(Window owner, String baseName, String label, String ext) {
        FileChooser fc = new FileChooser();
        fc.setInitialFileName(baseName + "_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                + ext.substring(1));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(label, ext));
        return fc.showSaveDialog(owner);
    }

    private static void writeCsvLine(FileOutputStream out, List<String> values) throws Exception {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) out.write(',');
            out.write(csv(values.get(i)).getBytes(StandardCharsets.UTF_8));
        }
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static String csv(String v) {
        String s = v == null ? "" : v;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
