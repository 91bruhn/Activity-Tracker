package activitytracker.ui;

import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.util.List;

/** Zeichnet das App-Symbol: ein Ring in den Farben der Standard-Timer. Keine Bilddateien nötig. */
final class Icons {

    private static final Color[] SEGMENTS = {
            Color.decode("#4CAF50"), Color.decode("#42A5F5"), Color.decode("#EF5350"), Color.decode("#FFB300")};
    private static final double[] SWEEPS = {150, 90, 50, 70};

    private Icons() {
    }

    static BufferedImage ring(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float stroke = Math.max(2f, size * 0.22f);
            double inset = stroke / 2 + size * 0.04;
            double d = size - 2 * inset;
            g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            double angle = 90; // oben beginnen, im Uhrzeigersinn
            for (int i = 0; i < SEGMENTS.length; i++) {
                g.setColor(SEGMENTS[i]);
                g.draw(new Arc2D.Double(inset, inset, d, d, angle, -SWEEPS[i], Arc2D.OPEN));
                angle -= SWEEPS[i];
            }
        } finally {
            g.dispose();
        }
        return img;
    }

    static Image toFx(BufferedImage img) {
        WritableImage fx = new WritableImage(img.getWidth(), img.getHeight());
        PixelWriter w = fx.getPixelWriter();
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                w.setArgb(x, y, img.getRGB(x, y));
            }
        }
        return fx;
    }

    /** Mehrere Größen, damit Windows für Taskleiste und Alt+Tab jeweils ein scharfes Bild hat. */
    static List<Image> windowIcons() {
        return List.of(16, 32, 48, 256).stream().map(s -> toFx(ring(s))).toList();
    }
}
