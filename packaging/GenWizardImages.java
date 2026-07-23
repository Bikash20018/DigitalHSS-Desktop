import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * Generates branded BMP wizard images for the Inno Setup installer:
 *   wizard-large.bmp / @2x  — the tall left panel on Welcome/Finished pages
 *   wizard-small.bmp / @2x  — the small top-right logo on inner pages
 * Run with a JDK 21:  java GenWizardImages.java <outDir>
 */
public class GenWizardImages {
    static final Color BLUE1 = new Color(0x1E88E5);
    static final Color BLUE2 = new Color(0x0D47A1);

    public static void main(String[] args) throws Exception {
        File dir = new File(args.length > 0 ? args[0] : ".");
        dir.mkdirs();
        writeLarge(dir, "wizard-large.bmp", 164, 314);
        writeLarge(dir, "wizard-large@2x.bmp", 328, 628);
        writeSmall(dir, "wizard-small.bmp", 55, 58);
        writeSmall(dir, "wizard-small@2x.bmp", 110, 116);
        System.out.println("Wizard images written to " + dir.getAbsolutePath());
    }

    static BufferedImage loadSchoolLogo(File dir) {
        for (File candidate : new File[]{
                new File(dir, "logo_school.png"),
                new File("logo_school.png"),
                new File("packaging/logo_school.png")
        }) {
            if (candidate.isFile()) {
                try { return ImageIO.read(candidate); } catch (IOException ignored) {}
            }
        }
        return null;
    }

    static Graphics2D hq(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }

    static void writeLarge(File dir, String name, int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = hq(img);
        g.setPaint(new GradientPaint(0, 0, BLUE1, w, h, BLUE2));
        g.fillRect(0, 0, w, h);

        // Faint decorative circles for depth.
        g.setColor(new Color(255, 255, 255, 18));
        g.fill(new Ellipse2D.Float(-w * 0.3f, h * 0.55f, w * 1.2f, w * 1.2f));
        g.setColor(new Color(255, 255, 255, 14));
        g.fill(new Ellipse2D.Float(w * 0.45f, -w * 0.4f, w, w));

        BufferedImage logo = loadSchoolLogo(dir);
        if (logo != null) {
            int logoSize = Math.round(w * 0.60f);
            int lx = (w - logoSize) / 2;
            int ly = Math.round(h * 0.05f);
            g.drawImage(logo, lx, ly, logoSize, logoSize, null);
        } else {
            drawCap(g, w * 0.5, h * 0.34, w * 0.30);
        }

        g.setColor(Color.WHITE);
        g.setFont(new Font("Segoe UI", Font.BOLD, Math.round(w * 0.135f)));
        center(g, "Digital HSS", w, (int) (h * 0.76));
        g.setColor(new Color(255, 255, 255, 210));
        g.setFont(new Font("Segoe UI", Font.PLAIN, Math.round(w * 0.060f)));
        center(g, "Haraiya Secondary School", w, (int) (h * 0.83));
        g.dispose();
        ImageIO.write(img, "bmp", new File(dir, name));
    }

    static void writeSmall(File dir, String name, int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = hq(img);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);

        BufferedImage logo = loadSchoolLogo(dir);
        if (logo != null) {
            g.drawImage(logo, 0, 0, w, h, null);
        } else {
            float pad = w * 0.06f, arc = w * 0.32f;
            RoundRectangle2D bg = new RoundRectangle2D.Float(pad, pad, w - 2 * pad, h - 2 * pad, arc, arc);
            g.setPaint(new GradientPaint(0, 0, BLUE1, w, h, BLUE2));
            g.fill(bg);
            drawCap(g, w * 0.5, h * 0.48, w * 0.30);
        }
        g.dispose();
        ImageIO.write(img, "bmp", new File(dir, name));
    }

    /** White mortarboard with a gold tassel, centred at (cx,cy). Kept as fallback. */
    static void drawCap(Graphics2D g, double cx, double cy, double w) {
        double h = w * 0.4;
        g.setColor(Color.WHITE);
        Path2D board = new Path2D.Double();
        board.moveTo(cx, cy - h);
        board.lineTo(cx + w, cy);
        board.lineTo(cx, cy + h);
        board.lineTo(cx - w, cy);
        board.closePath();

        g.setColor(new Color(0xE3F2FD));
        double bw = w * 0.52, by = cy + h * 0.15, bh = w * 0.4;
        Path2D base = new Path2D.Double();
        base.moveTo(cx - bw, by);
        base.lineTo(cx + bw, by);
        base.lineTo(cx + bw * 0.86, by + bh);
        base.curveTo(cx + bw * 0.4, by + bh * 1.5, cx - bw * 0.4, by + bh * 1.5, cx - bw * 0.86, by + bh);
        base.closePath();
        g.fill(base);

        g.setColor(Color.WHITE);
        g.fill(board);

        double tx = cx + w * 0.62, btn = w * 0.06;
        g.setColor(new Color(0xFFC107));
        g.fill(new Ellipse2D.Double(cx - btn, cy - h - btn, btn * 2, btn * 2));
        g.setStroke(new BasicStroke((float) (w * 0.03), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D tassel = new Path2D.Double();
        tassel.moveTo(cx, cy - h);
        tassel.curveTo(tx, cy - h * 0.4, tx, cy + h * 0.2, tx, cy + h * 1.4);
        g.draw(tassel);
        g.fill(new Ellipse2D.Double(tx - btn * 1.2, cy + h * 1.4, btn * 2.4, btn * 3.2));
    }

    static void center(Graphics2D g, String text, int w, int y) {
        int tw = g.getFontMetrics().stringWidth(text);
        g.drawString(text, (w - tw) / 2, y);
    }
}
