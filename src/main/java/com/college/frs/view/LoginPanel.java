package com.college.frs.view;

import com.college.frs.service.FaceRecognitionService;
import com.college.frs.service.FaceRecognitionService.DebugCandidate;
import com.college.frs.service.FaceRecognitionService.RecognitionResult;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * LoginPanel — v7.0 (Confidence Display Edition)
 *
 * Changes over v6.1:
 *
 *   CONFIDENCE OVERLAY (Part 3)
 *     - updateFrame() has a new overload that accepts a RecognitionResult
 *       and paints a colour-coded confidence panel over the camera feed:
 *
 *           Name:        Prem Dogra
 *           Confidence:  78%
 *           Status:      Verified  /  PIN Required  /  Unknown
 *
 *     - Colours: green >= 75 %, yellow 60–74 %, red < 60 % (Part 3.2)
 *     - The original updateFrame(BufferedImage) still works so existing
 *       callers that pass pre-annotated Mats are unchanged.
 *
 *   DEBUG PANEL (Part 3.3)
 *     - When FaceRecognitionService.DEBUG_RECOGNITION is true and the
 *       result carries debugCandidates, a compact score panel is drawn:
 *
 *           1. Prem  → 0.76
 *           2. Aman  → 0.71
 *           3. Rahul → 0.65
 *
 *   PULSING DOT + LIVE CLOCK  (unchanged from v6.1)
 *   LAYOUT                    (unchanged from v6.1)
 */
public class LoginPanel extends JPanel {

    // ── Colours for confidence zones ─────────────────────────────────────────
    /** AWT green — used for >= THRESHOLD_STRONG (75 %). */
    private static final Color OVERLAY_GREEN  = new Color(50, 200, 50);
    /** AWT amber — used for 60–74 %. */
    private static final Color OVERLAY_AMBER  = new Color(220, 160, 30);
    /** AWT red   — used for < 60 % or unknown. */
    private static final Color OVERLAY_RED    = new Color(200, 50, 50);

    // ── UI constants ──────────────────────────────────────────────────────────
    private static final int OVERLAY_FONT_SIZE = 14;
    private static final int OVERLAY_PADDING   = 10;
    private static final int OVERLAY_LINE_H    = 20;

    // ── Camera display ────────────────────────────────────────────────────────
    private final JLabel cameraLabel;

    // ── Status bar ────────────────────────────────────────────────────────────
    private final JLabel clockLabel;
    private final JLabel pulseLabel;
    private final Timer  clockTimer;
    private final Timer  pulseTimer;
    private boolean      pulseOn = true;

    // ── Current recognition result (set from camera thread via SwingUtilities) ─
    /** Written on the EDT; read in paintComponent — no volatile needed. */
    private RecognitionResult currentResult = null;
    /** Set alongside currentResult for the overlay name. */
    private String            currentName   = null;

    // ══════════════════════════════════════════════════════════════════════════
    //  CONSTRUCTOR
    // ══════════════════════════════════════════════════════════════════════════

    public LoginPanel() {
        setLayout(new BorderLayout());
        setBackground(Color.BLACK);

        // ── Header ────────────────────────────────────────────────────────────
        JLabel title = new JLabel("Face Recognition System", SwingConstants.CENTER);
        title.setForeground(Color.WHITE);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        title.setBorder(new EmptyBorder(12, 0, 8, 0));
        add(title, BorderLayout.NORTH);

        // ── Camera feed ───────────────────────────────────────────────────────
        cameraLabel = new JLabel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                // Paint the confidence overlay AFTER the camera frame
                if (currentResult != null) {
                    paintConfidenceOverlay((Graphics2D) g, currentResult, currentName);
                }
            }
        };
        cameraLabel.setHorizontalAlignment(SwingConstants.CENTER);
        cameraLabel.setBackground(Color.DARK_GRAY);
        cameraLabel.setOpaque(true);
        add(cameraLabel, BorderLayout.CENTER);

        // ── Status bar ────────────────────────────────────────────────────────
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBackground(new Color(30, 30, 30));
        statusBar.setBorder(new EmptyBorder(6, 12, 6, 12));

        pulseLabel = new JLabel("● SCANNING");
        pulseLabel.setForeground(new Color(80, 200, 80));
        pulseLabel.setFont(pulseLabel.getFont().deriveFont(Font.BOLD, 12f));

        clockLabel = new JLabel(currentTime(), SwingConstants.RIGHT);
        clockLabel.setForeground(new Color(160, 160, 160));
        clockLabel.setFont(clockLabel.getFont().deriveFont(12f));

        statusBar.add(pulseLabel, BorderLayout.WEST);
        statusBar.add(clockLabel, BorderLayout.EAST);
        add(statusBar, BorderLayout.SOUTH);

        // ── Timers ────────────────────────────────────────────────────────────
        clockTimer = new Timer(1000, e -> clockLabel.setText(currentTime()));
        clockTimer.start();

        pulseTimer = new Timer(800, e -> {
            pulseOn = !pulseOn;
            pulseLabel.setForeground(pulseOn
                    ? new Color(80, 200, 80)
                    : new Color(30, 30, 30));
        });
        pulseTimer.start();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  FRAME UPDATE  (called from AppController on the EDT)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Updates the camera label with a pre-annotated image.
     * Compatible with the v6.1 calling convention where AppController already
     * drew the overlay via drawFaceOverlay().
     */
    public void updateFrame(BufferedImage image) {
        if (image != null) {
            cameraLabel.setIcon(new ImageIcon(image));
        }
    }

    /**
     * Updates the camera label AND stores the latest RecognitionResult so
     * paintComponent() can render the confidence overlay natively in Swing.
     *
     * Call this when you want the confidence panel drawn in Swing colours
     * (auto dark-mode aware) rather than OpenCV BGR colours.
     *
     * @param image  raw camera frame (no OpenCV overlay)
     * @param result latest recognition result (may be null if no face)
     * @param name   resolved display name (may be null if unknown)
     */
    public void updateFrame(BufferedImage image, RecognitionResult result, String name) {
        if (image != null) {
            cameraLabel.setIcon(new ImageIcon(image));
        }
        this.currentResult = result;
        this.currentName   = name;
        cameraLabel.repaint();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  CONFIDENCE OVERLAY  (Part 3)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Paints a semi-transparent confidence panel in the bottom-left corner
     * of the camera label.
     *
     * Layout:
     *   ┌─────────────────────────────┐
     *   │  Name:        Prem Dogra    │
     *   │  Confidence:  78%           │
     *   │  Status:      Verified      │
     *   │                             │  ← only when debug mode on:
     *   │  1. Prem  → 0.76            │
     *   │  2. Aman  → 0.71            │
     *   │  3. Rahul → 0.65            │
     *   └─────────────────────────────┘
     *
     * Colour of the panel border and text tracks confidence zone (Part 3.2):
     *   green  >= THRESHOLD_STRONG (0.75)
     *   amber   0.60–0.74
     *   red    < 0.60 or unrecognized
     */
    private void paintConfidenceOverlay(Graphics2D g2,
                                        RecognitionResult result,
                                        String name) {
        if (result == null) return;

        // Choose colour zone
        Color zoneColor;
        String statusText;
        String nameText;
        String confText;

        if (!result.isRecognized()) {
            zoneColor  = OVERLAY_RED;
            statusText = "Unknown";
            nameText   = "Unknown";
            confText   = "--";
        } else if (result.isDirectLogin()) {
            zoneColor  = OVERLAY_GREEN;
            statusText = "Verified";
            nameText   = name != null ? name : "User #" + result.getLabel();
            confText   = result.getConfidencePct() + "%";
        } else {
            zoneColor  = OVERLAY_AMBER;
            statusText = "PIN Required";
            nameText   = name != null ? name : "User #" + result.getLabel();
            confText   = result.getConfidencePct() + "%";
        }

        // Build lines to paint
        String[] mainLines = {
                "Name:        " + nameText,
                "Confidence:  " + confText,
                "Status:      " + statusText
        };

        // Debug candidates (Part 3.3)
        List<DebugCandidate> debug = FaceRecognitionService.DEBUG_RECOGNITION
                ? result.debugCandidates : null;
        int debugCount = (debug != null) ? debug.size() : 0;

        int totalLines = mainLines.length + (debugCount > 0 ? 1 + debugCount : 0);
        int panelW     = 240;
        int panelH     = OVERLAY_PADDING * 2 + totalLines * OVERLAY_LINE_H;

        int panelX = OVERLAY_PADDING;
        int panelY = cameraLabel.getHeight() - panelH - OVERLAY_PADDING;

        // Semi-transparent background
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(new Color(0, 0, 0, 160));
        g2.fillRoundRect(panelX, panelY, panelW, panelH, 10, 10);

        // Coloured border
        g2.setColor(zoneColor);
        g2.setStroke(new BasicStroke(2f));
        g2.drawRoundRect(panelX, panelY, panelW, panelH, 10, 10);

        // Text
        g2.setFont(new Font("SansSerif", Font.BOLD, OVERLAY_FONT_SIZE));
        int textX = panelX + OVERLAY_PADDING;
        int textY = panelY + OVERLAY_PADDING + OVERLAY_LINE_H - 4;

        for (String line : mainLines) {
            // Shadow
            g2.setColor(Color.BLACK);
            g2.drawString(line, textX + 1, textY + 1);
            g2.setColor(zoneColor);
            g2.drawString(line, textX, textY);
            textY += OVERLAY_LINE_H;
        }

        // Debug section (Part 3.3)
        if (debugCount > 0) {
            textY += 4; // small gap
            g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
            g2.setColor(new Color(180, 180, 180));
            for (int i = 0; i < debugCount; i++) {
                DebugCandidate dc = debug.get(i);
                // Name resolved lazily — AppController stores it in currentName only
                // for the primary; debug entries carry faceId only.
                String dcLine = (i + 1) + ". #" + dc.faceId +
                        "  →  " + String.format("%.2f", dc.score);
                g2.setColor(Color.BLACK);
                g2.drawString(dcLine, textX + 1, textY + 1);
                g2.setColor(new Color(200, 200, 200));
                g2.drawString(dcLine, textX, textY);
                textY += OVERLAY_LINE_H;
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  LOCKOUT OVERLAY  (shown by AppController when session is locked)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Resets the confidence overlay and shows a "LOCKED — Ns" banner.
     * Called from AppController when the session is in lockout.
     *
     * The camera frame itself already carries the OpenCV text drawn by
     * AppController; this method just clears the Swing overlay to avoid
     * double-rendering.
     */
    public void showLockout(int secondsRemaining) {
        this.currentResult = null;
        this.currentName   = null;
        // The frame passed to updateFrame() already has the OpenCV text
        cameraLabel.repaint();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  HELPERS
    // ══════════════════════════════════════════════════════════════════════════

    private String currentTime() {
        return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
    }

    /** Stops internal timers.  Call when the panel is removed from the frame. */
    public void dispose() {
        clockTimer.stop();
        pulseTimer.stop();
    }
}