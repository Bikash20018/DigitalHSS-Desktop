import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.List;

/**
 * Generates the app icon as icon.png (256px) and a multi-resolution icon.ico.
 * If logo_school.png exists in the output folder, it uses that school logo;
 * otherwise it falls back to the old generated graduation-cap badge.
 */
public class GenIcon {
    public static void main(String[] args) throws Exception {
        File outDir = new File(args.length > 0 ? args[0] : ".");
        outDir.mkdirs();
        BufferedImage master = loadSchoolLogo(outDir);
        if (master == null) master = render(1024);

        ImageIO.write(scale(master, 256), "png", new File(outDir, "icon.png"));

        int[] sizes = {16, 24, 32, 48, 64, 128, 256};
        BufferedImage[] imgs = new BufferedImage[sizes.length];
        for (int i = 0; i < sizes.length; i++) imgs[i] = scale(master, sizes[i]);
        writeIco(new File(outDir, "icon.ico"), imgs);

        System.out.println("Icon written to " + outDir.getAbsolutePath());
    }

    static BufferedImage loadSchoolLogo(File outDir) throws IOException {
        File logo = new File(outDir, "logo_school.png");
        if (!logo.isFile()) return null;
        BufferedImage src = ImageIO.read(logo);
        if (src == null) return null;
        return fitSquare(src, 1024);
    }

    static BufferedImage fitSquare(BufferedImage src, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int side = Math.min(src.getWidth(), src.getHeight());
        int sx = (src.getWidth() - side) / 2;
        int sy = (src.getHeight() - side) / 2;
        g.drawImage(src, 0, 0, size, size, sx, sy, sx + side, sy + side, null);
        g.dispose();
        return out;
    }

    /** Draw the icon at the given resolution. */
    static BufferedImage render(int s) {
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // Rounded-rect background with a brand-blue diagonal gradient.
        float pad = s * 0.06f;
        float arc = s * 0.24f;
        RoundRectangle2D bg = new RoundRectangle2D.Float(pad, pad, s - 2 * pad, s - 2 * pad, arc, arc);
        g.setPaint(new GradientPaint(0, 0, new Color(0x1E88E5), s, s, new Color(0x0D47A1)));
        g.fill(bg);

        // Subtle top sheen.
        g.setPaint(new GradientPaint(0, pad, new Color(255, 255, 255, 60), 0, s * 0.55f, new Color(255, 255, 255, 0)));
        g.fill(bg);

        // Graduation cap (mortarboard) in white.
        double cx = s * 0.5, cy = s * 0.46;
        double w = s * 0.40;   // half-width of the board
        double h = s * 0.16;   // vertical squash of the diamond
        g.setColor(Color.WHITE);
        Path2D board = new Path2D.Double();
        board.moveTo(cx, cy - h);
        board.lineTo(cx + w, cy);
        board.lineTo(cx, cy + h);
        board.lineTo(cx - w, cy);
        board.closePath();
        g.fill(board);

        // Cap base (the head part) below the board.
        g.setColor(new Color(0xE3F2FD));
        double bw = w * 0.52, by = cy + h * 0.15, bh = s * 0.16;
        Path2D base = new Path2D.Double();
        base.moveTo(cx - bw, by);
        base.lineTo(cx + bw, by);
        base.lineTo(cx + bw * 0.86, by + bh);
        base.curveTo(cx + bw * 0.4, by + bh * 1.5, cx - bw * 0.4, by + bh * 1.5, cx - bw * 0.86, by + bh);
        base.closePath();
        g.fill(base);

        // Re-draw board on top so it overlaps the base cleanly.
        g.setColor(Color.WHITE);
        g.fill(board);

        // Button + tassel.
        double tx = cx + w * 0.62;
        g.setColor(new Color(0xFFC107));
        double btn = s * 0.022;
        g.fill(new Ellipse2D.Double(cx - btn, cy - h - btn, btn * 2, btn * 2));
        g.setStroke(new BasicStroke((float) (s * 0.012), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0xFFC107));
        Path2D tassel = new Path2D.Double();
        tassel.moveTo(cx, cy - h);
        tassel.curveTo(tx, cy - h * 0.4, tx, cy + h * 0.2, tx, cy + h * 1.4);
        g.draw(tassel);
        g.fill(new Ellipse2D.Double(tx - btn * 1.2, cy + h * 1.4, btn * 2.4, btn * 3.2));

        g.dispose();
        return img;
    }

    static BufferedImage scale(BufferedImage src, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, size, size, null);
        g.dispose();
        return out;
    }

    /** Write a Windows .ico containing PNG-encoded entries (Vista+ supports PNG in ICO). */
    static void writeIco(File file, BufferedImage[] images) throws IOException {
        byte[][] png = new byte[images.length][];
        for (int i = 0; i < images.length; i++) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            ImageIO.write(images[i], "png", b);
            png[i] = b.toByteArray();
        }
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))) {
            // ICONDIR
            writeLE16(out, 0);                 // reserved
            writeLE16(out, 1);                 // type = icon
            writeLE16(out, images.length);     // count

            int offset = 6 + images.length * 16;
            for (int i = 0; i < images.length; i++) {
                int dim = images[i].getWidth();
                out.writeByte(dim >= 256 ? 0 : dim);   // width (0 = 256)
                out.writeByte(dim >= 256 ? 0 : dim);   // height
                out.writeByte(0);                       // palette
                out.writeByte(0);                       // reserved
                writeLE16(out, 1);                      // color planes
                writeLE16(out, 32);                     // bpp
                writeLE32(out, png[i].length);          // size of data
                writeLE32(out, offset);                 // offset
                offset += png[i].length;
            }
            for (byte[] p : png) out.write(p);
        }
    }

    static void writeLE16(DataOutputStream o, int v) throws IOException {
        o.writeByte(v & 0xFF); o.writeByte((v >> 8) & 0xFF);
    }
    static void writeLE32(DataOutputStream o, int v) throws IOException {
        o.writeByte(v & 0xFF); o.writeByte((v >> 8) & 0xFF);
        o.writeByte((v >> 16) & 0xFF); o.writeByte((v >> 24) & 0xFF);
    }
}
