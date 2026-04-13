package com.college.frs;

import com.college.frs.controller.AppController;
import com.college.frs.model.User;
import com.college.frs.utils.FileUtils;
import com.college.frs.service.FaceRecognitionService;
import com.college.frs.view.MainFrame;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javax.swing.*;
import java.awt.*;

/**
 * Application entry point.
 *
 * Startup sequence:
 *  1. Apply FlatLaf dark theme
 *  2. Ensure runtime directories exist
 *  3. Show splash screen
 *  4. Build MVC (AppController + MainFrame)
 *  5. Start camera + recognition automatically — no manual button press needed
 */
public class Main {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        nu.pattern.OpenCV.loadLocally();
        // 1. Look & feel
        try {
            UIManager.setLookAndFeel(new FlatDarkLaf());
            FlatLaf.updateUI();
            UIManager.put("Button.arc",                999);
            UIManager.put("Component.arc",             8);
            UIManager.put("TextComponent.arc",         8);
            UIManager.put("ScrollBar.thumbArc",        999);
            UIManager.put("Table.showHorizontalLines", true);
            UIManager.put("Table.showVerticalLines",   false);
        } catch (Exception e) {
            LOG.warn("FlatLaf not available, using system L&F");
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (Exception ignored) {}
        }

        // 2. Directories
        FileUtils.ensureDirectories();

        // 3. Splash
        JWindow splash = buildSplash();
        splash.setVisible(true);

        // 4 + 5. Build frame and auto-start
        SwingUtilities.invokeLater(() -> {
            try {
                // Create Face Service
                FaceRecognitionService faceService = new FaceRecognitionService();

                // Step 1: Create frame FIRST (temporary null controller)
                MainFrame frame = new MainFrame(null);

// Step 2: Create controller WITH frame
                AppController controller = new AppController(faceService, frame);

// Step 3: Inject controller into frame
                frame.setController(controller);

                // (Important) if controller needs frame, set it internally via constructor logic
                // OR ignore if not required

                new Timer(1800, e -> {
                    splash.dispose();

                    frame.setVisible(true);
                    controller.startCamera();
                    if (!controller.getFaceService().isModelTrained()) {
                        System.out.println("⚠ No face data available. Please register user.");
                    }
                }) {{ setRepeats(false); start(); }};

            } catch (Exception ex) {
                splash.dispose();
                LOG.error("Fatal startup error", ex);
            }
        });
    }

    private static JWindow buildSplash() {
        JWindow w = new JWindow();
        w.setSize(440, 270);
        w.setLocationRelativeTo(null);

        JPanel panel = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0,0,new Color(15,52,96),getWidth(),getHeight(),new Color(41,128,185)));
                g2.fillRoundRect(0,0,getWidth(),getHeight(),20,20);
                g2.dispose();
            }
        };

        JLabel title = new JLabel("Face Recognition System", SwingConstants.CENTER);
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setForeground(Color.WHITE);

        JLabel sub = new JLabel("Attendance  •  Access Control  •  v1.0", SwingConstants.CENTER);
        sub.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        sub.setForeground(new Color(180, 210, 240));

        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true);
        bar.setForeground(new Color(52, 200, 120));
        bar.setBackground(new Color(30, 80, 130));
        bar.setBorder(BorderFactory.createEmptyBorder(0, 50, 0, 50));
        bar.setPreferredSize(new Dimension(0, 6));

        JLabel loading = new JLabel("Initialising OpenCV & database…", SwingConstants.CENTER);
        loading.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        loading.setForeground(new Color(140, 180, 220));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(45, 30, 35, 30));
        content.add(title);
        content.add(Box.createVerticalStrut(8));
        content.add(sub);
        content.add(Box.createVerticalStrut(32));
        content.add(bar);
        content.add(Box.createVerticalStrut(12));
        content.add(loading);

        panel.add(content, BorderLayout.CENTER);
        w.setContentPane(panel);
        return w;
    }
}

