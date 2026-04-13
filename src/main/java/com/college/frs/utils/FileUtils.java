package com.college.frs.utils;

import org.opencv.core.Mat;
import org.opencv.imgcodecs.Imgcodecs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.io.*;
import java.nio.file.*;

/**
 * File-path helpers and OpenCV <-> Swing image conversion utilities.
 */
public final class FileUtils {

    private static final Logger LOG = LoggerFactory.getLogger(FileUtils.class);

    public static final String DATASET_DIR  = "faces";
    public static final String MODEL_DIR    = "trained_model";
    public static final String PROFILES_DIR = "profiles";

    private FileUtils() {}

    public static void ensureDirectories() {
        for (String d : new String[]{DATASET_DIR, MODEL_DIR, PROFILES_DIR, "logs"}) {
            new File(d).mkdirs();
        }
    }

    public static String userDatasetDir(int faceId)  { return DATASET_DIR  + File.separator + faceId; }
    public static String profileImagePath(int userId){ return PROFILES_DIR + File.separator + "user_" + userId + ".jpg"; }
    public static boolean modelExists()              { return new File(MODEL_DIR + File.separator + "model.yml").exists(); }

    public static int countSamples(int faceId) {
        File dir = new File(userDatasetDir(faceId));
        if (!dir.exists()) return 0;
        String[] imgs = dir.list((d, n) -> n.endsWith(".jpg") || n.endsWith(".png"));
        return imgs == null ? 0 : imgs.length;
    }

    /**
     * Converts an OpenCV BGR Mat to a Swing ImageIcon.
     * Called every frame from the camera loop.
     */
    public static ImageIcon matToImageIcon(Mat mat) {
        if (mat == null || mat.empty()) return null;
        int type = mat.channels() == 1 ? BufferedImage.TYPE_BYTE_GRAY : BufferedImage.TYPE_3BYTE_BGR;
        BufferedImage bi = new BufferedImage(mat.cols(), mat.rows(), type);
        byte[] data = ((DataBufferByte) bi.getRaster().getDataBuffer()).getData();
        mat.get(0, 0, data);
        return new ImageIcon(bi);
    }

    /** Loads and scales an image from disk. Returns a placeholder on failure. */
    public static ImageIcon loadImage(String path, int w, int h) {
        if (path == null || path.isBlank()) return UIUtils.defaultAvatarIcon(w);
        try {
            File f = new File(path);
            if (!f.exists()) return UIUtils.defaultAvatarIcon(w);
            BufferedImage bi = ImageIO.read(f);
            if (bi == null) return UIUtils.defaultAvatarIcon(w);
            return new ImageIcon(bi.getScaledInstance(w, h, Image.SCALE_SMOOTH));
        } catch (IOException e) {
            LOG.warn("Cannot load image '{}': {}", path, e.getMessage());
            return UIUtils.defaultAvatarIcon(w);
        }
    }

    /** Saves a BGR Mat as JPEG profile image. */
    public static String saveProfileImage(Mat frame, int userId) {
        new File(PROFILES_DIR).mkdirs();
        String path = profileImagePath(userId);
        boolean ok  = Imgcodecs.imwrite(path, frame);
        return ok ? path : null;
    }

    /** Recursively deletes a user''s dataset directory. */
    public static boolean deleteUserDataset(int faceId) {
        File dir = new File(userDatasetDir(faceId));
        if (!dir.exists()) return true;
        try {
            Files.walk(dir.toPath())
                 .sorted(java.util.Comparator.reverseOrder())
                 .map(Path::toFile)
                 .forEach(File::delete);
            return true;
        } catch (IOException e) {
            LOG.error("Error deleting dataset faceId={}", faceId, e);
            return false;
        }
    }
}
