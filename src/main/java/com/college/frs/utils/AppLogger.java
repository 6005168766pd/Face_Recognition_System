package com.college.frs.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Centralised application logging helper.
 * Wraps SLF4J / Logback and also writes important events to a flat log file.
 */
public final class AppLogger {

    private static final Logger log = LoggerFactory.getLogger(AppLogger.class);
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static void logStartup() {
        ensureLogsDir();
        log.info("======================================================");
        log.info("  {} v{}  — started at {}",
                Config.APP_NAME, Config.APP_VERSION,
                LocalDateTime.now().format(FORMATTER));
        log.info("  Java : {}", System.getProperty("java.version"));
        log.info("  OS   : {} {}", System.getProperty("os.name"),
                System.getProperty("os.version"));
        log.info("======================================================");
    }

    public static void logRecognition(int userId, String name, double confidence) {
        log.info("[RECOGNITION] userId={}, name='{}', confidence={:.2f}", userId, name, confidence);
    }

    public static void logCapture(int userId, int imageIndex) {
        log.debug("[CAPTURE] userId={}, image #{}", userId, imageIndex);
    }

    public static void logTraining(int totalImages) {
        log.info("[TRAINING] Model trained on {} images", totalImages);
    }

    public static void logAttendance(int userId, String name, String event) {
        log.info("[ATTENDANCE] userId={}, name='{}', event={}", userId, name, event);
    }

    public static void logError(String context, Throwable t) {
        log.error("[ERROR] Context: {}", context, t);
    }

    private static void ensureLogsDir() {
        try {
            Path logsPath = Paths.get(Config.LOGS_DIR);
            if (!Files.exists(logsPath)) Files.createDirectories(logsPath);
        } catch (IOException e) {
            System.err.println("Could not create logs directory: " + e.getMessage());
        }
    }

    private AppLogger() {}
}
