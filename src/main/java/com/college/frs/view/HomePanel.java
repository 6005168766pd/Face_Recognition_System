package com.college.frs.view;

import com.college.frs.controller.AppController;
import com.college.frs.utils.UIUtils;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * The main home panel containing the live webcam view and control buttons
 * for face recognition mode.
 */
public class HomePanel extends JPanel {

    private final AppController controller;

    // ── Subcomponents ─────────────────────────────────────────
    private CameraPanel cameraPanel;

    // ── Buttons ───────────────────────────────────────────────
    private JButton startCameraBtn;
    private JButton stopCameraBtn;
    private JButton recogniseBtn;
    private JButton trainBtn;

    // ── Stats labels ──────────────────────────────────────────
    private JLabel modelStatusLabel;
    private JLabel totalUsersLabel;
    private JLabel todayAttLabel;

    public HomePanel(AppController controller) {
        this.controller = controller;
        setLayout(new BorderLayout(0, 0));
        setBackground(UIUtils.BG_PANEL);
        buildUI();
    }

    // ── Public API ────────────────────────────────────────────

    public CameraPanel getCameraPanel() { return cameraPanel; }

    /** Refreshes the statistics cards (users count, today attendance, model status). */
    public void refreshStats() {
        SwingWorker<int[], Void> w = new SwingWorker<>() {
            @Override
            protected int[] doInBackground() {
                int users = controller.getUserService().getAllUsers().size();
                int att    = controller.getAttendanceService()
                                       .getByDate(java.time.LocalDate.now()).size();
                return new int[]{users, att};
            }
            @Override
            protected void done() {
                try {
                    int[] data = get();
                    totalUsersLabel.setText(String.valueOf(data[0]));
                    todayAttLabel  .setText(String.valueOf(data[1]));
                    modelStatusLabel.setText(controller.getFaceService().isModelTrained()
                            ? "✔ Model Ready" : "⚠ Not Trained");
                    modelStatusLabel.setForeground(controller.getFaceService().isModelTrained()
                            ? UIUtils.ACCENT : UIUtils.WARNING);
                } catch (Exception ignored) {}
            }
        };
        w.execute();
    }

    // ── UI construction ───────────────────────────────────────

    private void buildUI() {
        // ── TOP: gradient header ──
        JPanel header = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setPaint(new GradientPaint(0, 0, UIUtils.PRIMARY_DARK, getWidth(), 0, UIUtils.PRIMARY));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        header.setOpaque(false);
        header.setBorder(new EmptyBorder(16, 20, 16, 20));

        JLabel title = new JLabel("🎭  Face Recognition System");
        title.setFont(UIUtils.FONT_TITLE);
        title.setForeground(Color.WHITE);

        JLabel subtitle = new JLabel("Real-time Attendance via Face Biometrics");
        subtitle.setFont(UIUtils.FONT_BODY);
        subtitle.setForeground(new Color(189, 210, 235));

        JPanel titleBlock = new JPanel();
        titleBlock.setLayout(new BoxLayout(titleBlock, BoxLayout.Y_AXIS));
        titleBlock.setOpaque(false);
        titleBlock.add(title);
        titleBlock.add(Box.createVerticalStrut(4));
        titleBlock.add(subtitle);
        header.add(titleBlock, BorderLayout.WEST);
        add(header, BorderLayout.NORTH);

        // ── CENTRE split: camera  |  controls ──
        JPanel centre = new JPanel(new GridBagLayout());
        centre.setBackground(UIUtils.BG_PANEL);
        centre.setBorder(new EmptyBorder(16, 16, 16, 16));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill    = GridBagConstraints.BOTH;
        gbc.insets  = new Insets(8, 8, 8, 8);
        gbc.weighty = 1.0;

        // Camera feed card
        JPanel camCard = UIUtils.createCard(10);
        camCard.setLayout(new BorderLayout());
        cameraPanel = new CameraPanel();
        camCard.add(cameraPanel, BorderLayout.CENTER);

        gbc.gridx = 0; gbc.weightx = 0.7;
        centre.add(camCard, gbc);

        // Right controls card
        JPanel controlCard = UIUtils.createCard(UIUtils.CARD_PADDING);
        controlCard.setLayout(new BoxLayout(controlCard, BoxLayout.Y_AXIS));

        // ── Stats mini-cards ──
        JLabel statsTitle = new JLabel("System Overview");
        statsTitle.setFont(UIUtils.FONT_SUBTITLE);
        statsTitle.setForeground(UIUtils.PRIMARY);
        statsTitle.setAlignmentX(CENTER_ALIGNMENT);
        controlCard.add(statsTitle);
        controlCard.add(Box.createVerticalStrut(10));

        totalUsersLabel  = bigStatLabel("0", "Registered Users", UIUtils.PRIMARY);
        todayAttLabel    = bigStatLabel("0", "Present Today",    UIUtils.ACCENT);
        modelStatusLabel = new JLabel("⚠ Not Trained");
        modelStatusLabel.setFont(UIUtils.FONT_LABEL);
        modelStatusLabel.setForeground(UIUtils.WARNING);
        modelStatusLabel.setAlignmentX(CENTER_ALIGNMENT);

        controlCard.add(buildStatCard(totalUsersLabel));
        controlCard.add(Box.createVerticalStrut(8));
        controlCard.add(buildStatCard(todayAttLabel));
        controlCard.add(Box.createVerticalStrut(6));
        controlCard.add(modelStatusLabel);
        controlCard.add(Box.createVerticalStrut(16));
        controlCard.add(UIUtils.hSeparator());
        controlCard.add(Box.createVerticalStrut(16));

        // ── Camera buttons ──
        JLabel camLabel = new JLabel("Camera Control");
        camLabel.setFont(UIUtils.FONT_SUBTITLE);
        camLabel.setForeground(UIUtils.PRIMARY);
        camLabel.setAlignmentX(CENTER_ALIGNMENT);
        controlCard.add(camLabel);
        controlCard.add(Box.createVerticalStrut(10));

        startCameraBtn = UIUtils.successButton("▶  Start Camera");
        stopCameraBtn  = UIUtils.dangerButton ("■  Stop Camera");
        startCameraBtn.setAlignmentX(CENTER_ALIGNMENT);
        stopCameraBtn .setAlignmentX(CENTER_ALIGNMENT);
        startCameraBtn.setMaximumSize(new Dimension(220, 38));
        stopCameraBtn .setMaximumSize(new Dimension(220, 38));

        controlCard.add(startCameraBtn);
        controlCard.add(Box.createVerticalStrut(8));
        controlCard.add(stopCameraBtn);
        controlCard.add(Box.createVerticalStrut(16));
        controlCard.add(UIUtils.hSeparator());
        controlCard.add(Box.createVerticalStrut(16));

        // ── Recognition buttons ──
        JLabel recLabel = new JLabel("Recognition");
        recLabel.setFont(UIUtils.FONT_SUBTITLE);
        recLabel.setForeground(UIUtils.PRIMARY);
        recLabel.setAlignmentX(CENTER_ALIGNMENT);
        controlCard.add(recLabel);
        controlCard.add(Box.createVerticalStrut(10));

        recogniseBtn = UIUtils.primaryButton("🔍  Start Recognition");
        trainBtn     = UIUtils.warningButton("⚙  Train Model");
        recogniseBtn.setAlignmentX(CENTER_ALIGNMENT);
        trainBtn    .setAlignmentX(CENTER_ALIGNMENT);
        recogniseBtn.setMaximumSize(new Dimension(220, 38));
        trainBtn    .setMaximumSize(new Dimension(220, 38));

        controlCard.add(recogniseBtn);
        controlCard.add(Box.createVerticalStrut(8));
        controlCard.add(trainBtn);
        controlCard.add(Box.createVerticalGlue());

        // Instructions
        JTextArea instructions = new JTextArea(
            "Instructions:\n" +
            "1. Start the camera\n" +
            "2. Ensure face is well-lit\n" +
            "3. Press 'Start Recognition'\n" +
            "4. Face the camera\n" +
            "5. Dashboard opens on match\n\n" +
            "Tip: Re-train after adding users."
        );
        instructions.setFont(UIUtils.FONT_SMALL);
        instructions.setForeground(UIUtils.TEXT_SECONDARY);
        instructions.setBackground(new Color(248, 249, 250));
        instructions.setBorder(new EmptyBorder(10, 10, 10, 10));
        instructions.setEditable(false);
        instructions.setLineWrap(true);
        instructions.setWrapStyleWord(true);
        controlCard.add(instructions);

        gbc.gridx = 1; gbc.weightx = 0.3;
        centre.add(controlCard, gbc);

        add(centre, BorderLayout.CENTER);

        // ── Wire up button actions ──
        startCameraBtn.addActionListener(e -> {
            controller.startCamera();

            cameraPanel.setStatus("Camera running – detecting faces", UIUtils.ACCENT);
            startCameraBtn.setEnabled(false);
            stopCameraBtn.setEnabled(true);
            recogniseBtn.setEnabled(true);
            refreshStats();
        });

        stopCameraBtn.addActionListener(e -> {
            controller.stopCamera();
            cameraPanel.clearFrame();
            cameraPanel.setStatus("Camera stopped", UIUtils.TEXT_SECONDARY);
            startCameraBtn.setEnabled(true);
            stopCameraBtn.setEnabled(false);
            recogniseBtn.setEnabled(false);
            updateRecogniseButton(false);
        });

        recogniseBtn.addActionListener(e -> {
            // Temporary UI toggle only (no backend recognition toggle)
            boolean nowEnabled = true;

            updateRecogniseButton(nowEnabled);
            cameraPanel.setStatus(
                    "Recognition mode ON – look at the camera",
                    UIUtils.ACCENT
            );
        });

        trainBtn.addActionListener(e -> {
            trainBtn.setEnabled(false);
            trainBtn.setText("⚙  Training…");
            SwingUtilities.invokeLater(() -> {
                trainBtn.setEnabled(true);
                trainBtn.setText("⚙  Train Model");
                refreshStats();
            });
        });

        // Initial button states
        stopCameraBtn .setEnabled(false);
        recogniseBtn  .setEnabled(false);
    }

    private void updateRecogniseButton(boolean active) {
        recogniseBtn.setText(active ? "⏹  Stop Recognition" : "🔍  Start Recognition");
    }

    // ── Stat card helpers ─────────────────────────────────────

    private JLabel bigStatLabel(String value, String desc, Color color) {
        JLabel lbl = new JLabel(value, SwingConstants.CENTER);
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 36));
        lbl.setForeground(color);
        lbl.setAlignmentX(CENTER_ALIGNMENT);
        lbl.setToolTipText(desc);
        return lbl;
    }

    private JPanel buildStatCard(JLabel valueLabel) {
        JPanel card = new JPanel() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(248, 249, 250));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
                g2.setColor(new Color(230, 230, 235));
                g2.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(8, 12, 8, 12));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        String desc = valueLabel.getToolTipText();
        JLabel descLbl = new JLabel(desc, SwingConstants.CENTER);
        descLbl.setFont(UIUtils.FONT_SMALL);
        descLbl.setForeground(UIUtils.TEXT_SECONDARY);
        descLbl.setAlignmentX(CENTER_ALIGNMENT);
        card.add(valueLabel);
        card.add(descLbl);
        return card;
    }
}
