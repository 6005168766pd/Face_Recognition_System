package com.college.frs.utils;

import org.opencv.core.Mat;
import org.opencv.core.MatOfByte;
import org.opencv.imgcodecs.Imgcodecs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Utility methods for converting between OpenCV Mat and Java BufferedImage / ImageIcon,
 * and for general image file operations.
 */
public final class ImageUtils {

    private static final Logger log = LoggerFactory.getLogger(ImageUtils.class);

    /**
     * Convert an OpenCV {@code Mat} (BGR) to a Java {@code BufferedImage} (RGB).
     * Returns a blank gray image on failure so the UI never crashes.
     */
    public static BufferedImage matToBufferedImage(Mat mat) {
        if (mat == null || mat.empty()) return blankImage(640, 480);
        MatOfByte buffer = new MatOfByte();
        try {
            Imgcodecs.imencode(".jpg", mat, buffer);
            byte[] bytes = buffer.toArray();
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            log.warn("matToBufferedImage failed", e);
            return blankImage(mat.cols(), mat.rows());
        }
    }

    /**
     * Scale a {@code BufferedImage} to fit within a bounding box while keeping aspect ratio.
     */
    public static ImageIcon scaledIcon(BufferedImage img, int maxW, int maxH) {
        if (img == null) return null;
        double scale = Math.min((double) maxW / img.getWidth(),
                                (double) maxH / img.getHeight());
        int w = (int)(img.getWidth()  * scale);
        int h = (int)(img.getHeight() * scale);
        Image scaled = img.getScaledInstance(w, h, Image.SCALE_SMOOTH);
        return new ImageIcon(scaled);
    }

    /**
     * Load an image from disk and scale it to fit the target dimensions.
     * Returns a gray placeholder if the file doesn't exist.
     */
    public static ImageIcon loadAndScale(String filePath, int maxW, int maxH) {
        if (filePath == null || filePath.isBlank()) return placeholderIcon(maxW, maxH);
        File f = new File(filePath);
        if (!f.exists()) { f = new File(Config.FACES_DIR + filePath + "/1.jpg"); }
        if (!f.exists()) return placeholderIcon(maxW, maxH);
        try {
            BufferedImage img = ImageIO.read(f);
            return scaledIcon(img, maxW, maxH);
        } catch (IOException e) {
            log.warn("Could not load image: {}", filePath, e);
            return placeholderIcon(maxW, maxH);
        }
    }

    /** Generate a first captured face image path for a user */
    public static String firstFaceImagePath(int userId) {
        String dir = Config.FACES_DIR + "user_" + userId;
        File folder = new File(dir);
        if (folder.exists()) {
            File[] files = folder.listFiles((d, n) -> n.endsWith(".jpg"));
            if (files != null && files.length > 0) return files[0].getAbsolutePath();
        }
        return null;
    }

    /** Ensure that the directory for a user's face images exists */
    public static File ensureUserFaceDir(int userId) {
        File dir = new File(Config.FACES_DIR + "user_" + userId);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    /** Count the images stored for a given user */
    public static int countUserFaceImages(int userId) {
        File dir = new File(Config.FACES_DIR + "user_" + userId);
        if (!dir.exists()) return 0;
        File[] files = dir.listFiles((d, n) -> n.endsWith(".jpg"));
        return (files == null) ? 0 : files.length;
    }

    // ── Private helpers ────────────────────────────────────────────────────

    private static BufferedImage blankImage(int w, int h) {
        BufferedImage bi = new BufferedImage(Math.max(w, 1), Math.max(h, 1),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bi.createGraphics();
        g.setColor(new Color(40, 40, 40));
        g.fillRect(0, 0, bi.getWidth(), bi.getHeight());
        g.dispose();
        return bi;
    }

    private static ImageIcon placeholderIcon(int w, int h) {
        BufferedImage bi = blankImage(w, h);
        Graphics2D g = bi.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(80, 80, 80));
        g.setFont(new Font("SansSerif", Font.PLAIN, 14));
        String msg = "No Image";
        FontMetrics fm = g.getFontMetrics();
        g.drawString(msg, (w - fm.stringWidth(msg)) / 2, h / 2);
        g.dispose();
        return new ImageIcon(bi);
    }

    private ImageUtils() {}
}
