import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

/** Генератор иконки приложения (без внешних загрузок). */
public class Icons {

    public static void main(String[] args) throws Exception {
        String res = args[0];
        String[][] densities = {
                {"mdpi", "48"}, {"hdpi", "72"}, {"xhdpi", "96"}, {"xxhdpi", "144"}, {"xxxhdpi", "192"}
        };
        for (String[] d : densities) {
            write(new File(res + "/mipmap-" + d[0] + "/ic_launcher.png"), Integer.parseInt(d[1]));
        }
        write(new File(res + "/drawable-nodpi/ic_launcher_512.png"), 512);
        System.out.println("Иконки готовы");
    }

    static void write(File file, int size) throws Exception {
        file.getParentFile().mkdirs();
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        double s = size;
        double pad = s * 0.05;
        RoundRectangle2D bg = new RoundRectangle2D.Double(pad, pad, s - 2 * pad, s - 2 * pad, s * 0.24, s * 0.24);
        g.setPaint(new GradientPaint(0f, 0f, new Color(0x22, 0x2C, 0x3A), (float) s, (float) s, new Color(0x12, 0x16, 0x1C)));
        g.fill(bg);
        g.setColor(new Color(0x30, 0x3C, 0x4B));
        g.setStroke(new BasicStroke((float) (s * 0.014)));
        g.draw(bg);

        float thick = (float) (s * 0.055);
        double[] rows = {0.34, 0.52, 0.70};

        // заголовок списка
        g.setColor(new Color(0xE9, 0xEE, 0xF3));
        g.setStroke(new BasicStroke(thick, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(s * 0.18, s * rows[0] - s * 0.05, s * 0.40, s * rows[0] - s * 0.05));
        g.setStroke(new BasicStroke(thick * 0.85f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x7F, 0x8C, 0x9A));
        g.draw(new Line2D.Double(s * 0.46, s * rows[0] - s * 0.05, s * 0.80, s * rows[0] - s * 0.05));

        // две отмеченные строки (зелёные галочки) и одна пустая
        for (int i = 1; i < 3; i++) {
            double y = s * rows[i];
            g.setColor(new Color(0x4C, 0xAF, 0x50));
            g.setStroke(new BasicStroke(thick * 0.95f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            Path2D check = new Path2D.Double();
            check.moveTo(s * 0.17, y);
            check.lineTo(s * 0.225, y + s * 0.055);
            check.lineTo(s * 0.33, y - s * 0.07);
            g.draw(check);

            g.setColor(new Color(0xC4, 0xCD, 0xD6));
            g.setStroke(new BasicStroke(thick * 0.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Double(s * 0.40, y, s * 0.80, y));
        }

        double y = s * rows[2];
        g.setColor(new Color(0x7F, 0x8C, 0x9A));
        g.setStroke(new BasicStroke(thick * 0.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Double(s * 0.17, y - s * 0.055, s * 0.14, s * 0.11, s * 0.03, s * 0.03));
        g.draw(new Line2D.Double(s * 0.40, y, s * 0.80, y));

        g.dispose();
        ImageIO.write(img, "PNG", file);
        System.out.println(file.getPath() + " (" + size + "px)");
    }
}
