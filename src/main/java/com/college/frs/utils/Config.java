//package com.college.frs.utils;
//
//import java.io.IOException;
//import java.io.InputStream;
//import java.util.Properties;
//
///**
// * Application-wide configuration constants and properties loader.
// * Values can be overridden by placing a config.properties file in resources/.
// */
//public final class Config {
//
//    // ── App metadata ─────────────────────────────────────────────────────
//    public static final String APP_NAME    = "Face Recognition System";
//    public static final String APP_VERSION = "1.0.0";
//    public static final String ORG_NAME    = "Your College / Organization";
//
//    // ── Database defaults (override in config.properties) ────────────────
//    public static String DB_URL      = "jdbc:mysql://localhost:3306/face_recognition_db?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
//    public static String DB_USER     = "root";
//    public static String DB_PASSWORD = "";
//
//    // ── Paths ─────────────────────────────────────────────────────────────
//    public static final String FACES_DIR         = "faces/";
//    public static final String TRAINED_MODEL_DIR = "trained_model/";
//    public static final String TRAINED_MODEL_FILE = TRAINED_MODEL_DIR + "lbph_model.xml";
//    public static final String HAAR_CASCADE_PATH =
//        "src/main/resources/haarcascades/haarcascade_frontalface_default.xml";
//    public static final String LOGS_DIR = "logs/";
//
//    // ── Camera settings ───────────────────────────────────────────────────
//    public static final int CAMERA_INDEX   = 0;   // default webcam
//    public static final int FRAME_WIDTH    = 640;
//    public static final int FRAME_HEIGHT   = 480;
//    public static final int FPS_TARGET     = 30;
//
//    // ── Face capture settings ─────────────────────────────────────────────
//    public static final int CAPTURE_COUNT  = 50;  // images to capture per user
//    public static final int CAPTURE_DELAY  = 100; // ms between captures
//
//    // ── Recognition thresholds ────────────────────────────────────────────
//    public static final double RECOGNITION_CONFIDENCE_THRESHOLD = 80.0;
//    // LBPH: lower = more confident match. Accept if confidence < threshold.
//
//    // ── UI ────────────────────────────────────────────────────────────────
//    public static final int WINDOW_WIDTH  = 1280;
//    public static final int WINDOW_HEIGHT = 780;
//
//    private static final Properties props = new Properties();
//
//    static {
//        try (InputStream is = Config.class.getClassLoader()
//                .getResourceAsStream("config.properties")) {
//            if (is != null) {
//                props.load(is);
//                DB_URL      = props.getProperty("db.url",      DB_URL);
//                DB_USER     = props.getProperty("db.user",     DB_USER);
//                DB_PASSWORD = props.getProperty("db.password", DB_PASSWORD);
//            }
//        } catch (IOException e) {
//            // config.properties is optional; defaults apply
//        }
//    }
//
//    private Config() {}
//}

package com.college.frs.utils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Application-wide configuration constants and properties loader.
 * Values can be overridden by placing a config.properties file in resources/.
 */
public final class Config {

    // ── App metadata ─────────────────────────────────────────────────────
    public static final String APP_NAME    = "Face Recognition System";
    public static final String APP_VERSION = "1.0.0";
    public static final String ORG_NAME    = "Your College / Organization";

    // ── Database defaults (override in config.properties) ────────────────
    public static String DB_URL      = "jdbc:mysql://localhost:3306/face_recognition_db?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
    public static String DB_USER     = "root";
    public static String DB_PASSWORD = "";

    // ── Paths ─────────────────────────────────────────────────────────────
    public static final String FACES_DIR         = "faces/";
    public static final String TRAINED_MODEL_DIR = "trained_model/";
    public static final String TRAINED_MODEL_FILE = TRAINED_MODEL_DIR + "lbph_model.xml";
    public static final String HAAR_CASCADE_PATH =
            "src/main/resources/haarcascades/haarcascade_frontalface_default.xml";
    public static final String LOGS_DIR = "logs/";

    // ── Camera settings ───────────────────────────────────────────────────
    public static final int CAMERA_INDEX   = 0;   // default webcam
    public static final int FRAME_WIDTH    = 640;
    public static final int FRAME_HEIGHT   = 480;
    public static final int FPS_TARGET     = 30;

    // ── Face capture settings ─────────────────────────────────────────────
    public static final int CAPTURE_COUNT  = 50;  // images to capture per user
    public static final int CAPTURE_DELAY  = 100; // ms between captures

    // ── Recognition thresholds ────────────────────────────────────────────
    public static final double RECOGNITION_CONFIDENCE_THRESHOLD = 80.0;
    // LBPH: lower = more confident match. Accept if confidence < threshold.

    // ── UI ────────────────────────────────────────────────────────────────
    public static final int WINDOW_WIDTH  = 1280;
    public static final int WINDOW_HEIGHT = 780;
    public static String get(String key, String defaultValue) {
        return props.getProperty(key, defaultValue);
    }
    private static final Properties props = new Properties();

    static {
        try (InputStream is = Config.class.getClassLoader()
                .getResourceAsStream("config.properties")) {
            if (is != null) {
                props.load(is);
                DB_URL      = props.getProperty("db.url",      DB_URL);
                DB_USER     = props.getProperty("db.user",     DB_USER);
                DB_PASSWORD = props.getProperty("db.password", DB_PASSWORD);
            }
        } catch (IOException e) {
            // config.properties is optional; defaults apply
        }
    }

    private Config() {}
}
