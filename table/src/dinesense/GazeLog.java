package dinesense;

import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.swing.JComponent;

/**
 * Raw gaze points in the Lab 8 heatmap format (logs/gaze_<session>.csv: "X, Y" pixels, no header, like
 * data-6.csv) and the screenshot the heatmap is drawn on (logs/gaze_bg_<session>.png).
 */
final class GazeLog {
    private final Path points;
    private final Path background;
    private BufferedWriter out;
    private boolean failed;

    GazeLog(Path folder, String session) {
        points = folder.resolve("gaze_" + session + ".csv");
        background = folder.resolve("gaze_bg_" + session + ".png");
    }

    synchronized void add(float[] xy) {
        if (failed) {
            return;
        }
        try {
            if (out == null) {
                out = Files.newBufferedWriter(points, StandardCharsets.UTF_8);
            }
            out.write(Math.round(xy[0]) + ", " + Math.round(xy[1]) + "\n");
            out.flush();
        } catch (IOException e) {
            failed = true;
            System.err.println("Could not write gaze points to " + points + ": " + e.getMessage());
        }
    }

    /** Must run on the Swing thread: paints the component into the background image. */
    void saveScreenshot(JComponent panel) {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        try {
            ImageIO.write(image, "png", background.toFile());
        } catch (IOException e) {
            System.err.println("Could not save the gaze background " + background + ": " + e.getMessage());
        }
    }
}
