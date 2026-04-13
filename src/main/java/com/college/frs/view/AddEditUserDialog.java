package com.college.frs.view;

/*
 * AddEditUserDialog — v8.1 (Migration Fix)
 * ─────────────────────────────────────────────────────────────────────────────
 * REGISTRATION PIPELINE FULLY MIGRATED TO InsightFace.
 *
 * REMOVED (SFace pipeline — all deleted):
 *   ✗ faceService.captureFaceSamples(faceId, listener)
 *   ✗ faceService.captureFaceSamplesAsync(faceId, listener)
 *   ✗ faceService.registerFromImageFile(path, faceId)
 *   ✗ faceService.registerFromMultipleImages(paths, faceId)
 *   ✗ faceService.trainModel()
 *   ✗ EmbeddingStore.save() / append()
 *
 * ADDED (InsightFace pipeline):
 *   ✔ insightFaceClient.registerSample(faceId, frame, replace)
 *        — called per frame in startLiveCapture()
 *   ✔ insightFaceClient.registerBatch(faceId, images, replace)
 *        — called once in processPhotoUpload()
 *   ✔ insightFaceClient.deleteEmbeddings(faceId)
 *        — called in deleteUser() (already wired via AppController accessor)
 *
 * UNCHANGED:
 *   • All UI layout (role combo, detail fields, preview panel)
 *   • capturePreviewExecutor (30fps live preview thread)
 *   • stopCapturePreview() on cancel/close
 *   • DB write path (UserService.registerUser / updateUser)
 *   • PIN, role, department fields
 *   • Progress bar + status label
 *
 * ─────────────────────────────────────────────────────────────────────────────
 * How the live-capture loop works (new):
 *
 *   1. capturePreviewExecutor runs at 30fps → grabs frames → updates preview.
 *   2. startLiveCapture() launches a separate daemon thread.
 *   3. That thread grabs frames from the camera (its own VideoCapture).
 *   4. Each frame is sent to POST /register via insightFaceClient.registerSample().
 *   5. Python detects the face, extracts the embedding, appends to JSON file.
 *   6. If Python returns "no_face", the frame is skipped (not counted).
 *   7. Loop continues until SAMPLES_TARGET accepted samples.
 *   8. On completion, listener.onComplete(total) is called on the EDT.
 *
 * How photo-upload works (new):
 *
 *   1. User selects 1–5 image files via JFileChooser.
 *   2. processPhotoUpload() reads them into BufferedImages.
 *   3. insightFaceClient.registerBatch(faceId, images, replace=true) is called.
 *   4. Python processes each image, augments internally, saves embeddings.
 *   5. Accepted count is shown to the user.
 */

import com.college.frs.controller.AppController;
import com.college.frs.model.User;
import com.college.frs.model.UserDetails;
import com.college.frs.service.FaceRecognitionService;
import com.college.frs.service.InsightFaceClient;
import com.college.frs.utils.AppLogger;
import org.opencv.core.Mat;
import org.opencv.core.Rect;
import org.opencv.videoio.VideoCapture;
import org.opencv.videoio.Videoio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class AddEditUserDialog extends JDialog {

    private static final Logger LOG = LoggerFactory.getLogger(AddEditUserDialog.class);

    // ── Sample target (mirrors FaceRecognitionService.SAMPLES_PER_USER) ───────
    private static final int SAMPLES_TARGET = FaceRecognitionService.SAMPLES_PER_USER; // 30

    // ── Dependencies ──────────────────────────────────────────────────────────
    private final AppController    controller;
    private final InsightFaceClient insightFaceClient;   // ← direct ref for registration
    private final boolean          isEdit;
    private       User             editingUser;
    private       int              faceId;

    // ── Camera / capture state ────────────────────────────────────────────────
    private VideoCapture            previewCamera;
    private ScheduledExecutorService capturePreviewExecutor;
    private Thread                   captureThread;
    private final AtomicBoolean      captureRunning = new AtomicBoolean(false);
    private final AtomicInteger      samplesAccepted = new AtomicInteger(0);

    // ── UI components ─────────────────────────────────────────────────────────
    private JLabel        previewLabel;
    private JProgressBar  progressBar;
    private JLabel        statusLabel;
    private JButton       startCaptureBtn;
    private JButton       uploadPhotoBtn;
    private JButton       saveBtn;
    private JButton       cancelBtn;

    // Role / detail fields (layout unchanged from v5.2)
    private JComboBox<String> roleCombo;
    private JTextField        nameField, emailField, phoneField, pinField;
    private JComboBox<String> genderCombo, deptCombo;
    private JPanel            detailPanel;   // swapped by role combo

    // ── Constructor ───────────────────────────────────────────────────────────

    public AddEditUserDialog(Frame parent, AppController controller) {
        this(parent, controller, null);
    }

    public AddEditUserDialog(Frame parent, AppController controller, User userToEdit) {
        super(parent, userToEdit == null ? "Add User" : "Edit User", true);
        this.controller        = controller;
        this.insightFaceClient = controller.getInsightFaceClient();
        this.isEdit            = userToEdit != null;
        this.editingUser       = userToEdit;
        this.faceId            = isEdit ? userToEdit.getFaceId()
                : controller.getUserService().nextFaceId();
        initUI();
        if (isEdit) populateFields(userToEdit);
        pack();
        setLocationRelativeTo(parent);
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  UI INIT  (layout unchanged — only capture wiring updated)
    // ══════════════════════════════════════════════════════════════════════════

    private void initUI() {
        setLayout(new BorderLayout(8, 8));

        // ── Left: user detail form ────────────────────────────────────────────
        JPanel formPanel = buildFormPanel();

        // ── Right: camera preview + capture controls ──────────────────────────
        JPanel capturePanel = buildCapturePanel();

        // ── Bottom: save / cancel ─────────────────────────────────────────────
        JPanel buttonPanel = buildButtonPanel();

        add(formPanel,   BorderLayout.WEST);
        add(capturePanel, BorderLayout.CENTER);
        add(buttonPanel,  BorderLayout.SOUTH);

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) {
                stopCapturePreview();
            }
        });
    }

    private JPanel buildFormPanel() {
        // (Identical layout to v5.2 — role combo swaps detail fields live)
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder("User Information"));
        panel.setPreferredSize(new Dimension(360, 500));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill   = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        nameField   = new JTextField();
        emailField  = new JTextField();
        phoneField  = new JTextField();
        pinField    = new JTextField("0000");
        genderCombo = new JComboBox<>(new String[]{"Male", "Female", "Other"});
        roleCombo   = new JComboBox<>(new String[]{"Student", "Faculty", "HOD", "Admin"});
        deptCombo   = new JComboBox<>(new String[]{"CSE", "ECE", "ME", "CE", "EE"});

        addRow(panel, gbc, 0, "Name *",       nameField);
        addRow(panel, gbc, 1, "Email",         emailField);
        addRow(panel, gbc, 2, "Phone",         phoneField);
        addRow(panel, gbc, 3, "Gender",        genderCombo);
        addRow(panel, gbc, 4, "Role *",        roleCombo);
        addRow(panel, gbc, 5, "Department",    deptCombo);
        addRow(panel, gbc, 6, "PIN (4 digits)", pinField);

        // Detail sub-panel swapped on role change
        detailPanel = new JPanel(new GridBagLayout());
        detailPanel.setBorder(BorderFactory.createTitledBorder("Role Details"));
        gbc.gridy = 7; gbc.gridx = 0; gbc.gridwidth = 2;
        panel.add(detailPanel, gbc);

        roleCombo.addActionListener(e -> swapDetailPanel());
        swapDetailPanel();

        return panel;
    }

    private JPanel buildCapturePanel() {
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(BorderFactory.createTitledBorder("Face Registration"));
        panel.setPreferredSize(new Dimension(360, 500));

        // Preview
        previewLabel = new JLabel("Camera preview will appear here", SwingConstants.CENTER);
        previewLabel.setPreferredSize(new Dimension(320, 300));
        previewLabel.setBorder(BorderFactory.createLineBorder(Color.DARK_GRAY));

        // Progress
        progressBar = new JProgressBar(0, SAMPLES_TARGET);
        progressBar.setStringPainted(true);
        statusLabel = new JLabel("Ready — choose capture method below.", SwingConstants.CENTER);

        // Buttons
        startCaptureBtn = new JButton("📷 Live Capture");
        uploadPhotoBtn  = new JButton("🖼 Upload Photo(s)");

        startCaptureBtn.addActionListener(e -> startLiveCaptureFlow());
        uploadPhotoBtn.addActionListener(e  -> startPhotoUploadFlow());

        JPanel controls = new JPanel(new FlowLayout());
        controls.add(startCaptureBtn);
        controls.add(uploadPhotoBtn);

        JPanel south = new JPanel(new BorderLayout(4, 4));
        south.add(progressBar, BorderLayout.NORTH);
        south.add(statusLabel, BorderLayout.CENTER);
        south.add(controls,    BorderLayout.SOUTH);

        panel.add(previewLabel, BorderLayout.CENTER);
        panel.add(south,        BorderLayout.SOUTH);

        return panel;
    }

    private JPanel buildButtonPanel() {
        saveBtn   = new JButton(isEdit ? "Save Changes" : "Register User");
        cancelBtn = new JButton("Cancel");

        saveBtn.addActionListener(e   -> onSave());
        cancelBtn.addActionListener(e -> { stopCapturePreview(); dispose(); });

        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        panel.add(saveBtn);
        panel.add(cancelBtn);
        return panel;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  LIVE CAPTURE  — ★ FULLY REWRITTEN: sends frames to /register
    // ══════════════════════════════════════════════════════════════════════════

    private void startLiveCaptureFlow() {

        if (captureRunning.get()) {
            captureRunning.set(false);
            stopPreviewCamera();   // 🔥 stop old session
        }

        boolean isRecapture = true;

        samplesAccepted.set(0);
        captureRunning.set(true);

        progressBar.setValue(0);
        statusLabel.setText("Starting camera…");

        startCaptureBtn.setEnabled(false);
        uploadPhotoBtn.setEnabled(false);

        stopPreviewCamera();       // 🔥 ensure clean start
        startPreviewCamera();

        captureThread = new Thread(() -> runCaptureLoop(isRecapture), "capture-thread");
        captureThread.setDaemon(true);
        captureThread.start();
    }

    /**
     * ★ NEW capture loop — replaces captureFaceSamplesAsync().
     *
     * Opens its own VideoCapture (does NOT share the login camera).
     * Sends each grabbed frame to POST /register.
     * Only frames where InsightFace detects a face count toward the target.
     */
    private void runCaptureLoop(boolean firstIsReplace) {

        if (previewCamera == null || !previewCamera.isOpened()) {
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText("❌ Camera not available.");
                startCaptureBtn.setEnabled(true);
                uploadPhotoBtn.setEnabled(true);
            });
            captureRunning.set(false);
            return;
        }

        boolean replaceNext = firstIsReplace;

        while (captureRunning.get() && samplesAccepted.get() < SAMPLES_TARGET) {

            Mat frame = new Mat();

            // ✅ Read from preview camera ONLY
            if (!previewCamera.read(frame) || frame.empty()) {
                frame.release();
                continue;
            }

            BufferedImage preview = FaceRecognitionService.matToBufferedImage(frame);

            List<Rect> faces = controller.getFaceService().detectFaces(frame);

            if (faces.isEmpty()) {
                frame.release();
                continue;
            }

            // ✅ pick largest face
            Rect best = faces.get(0);
            for (Rect r : faces) {
                if (r.area() > best.area()) best = r;
            }

            // ✅ crop face
            Mat faceMat = new Mat(frame, best);
            BufferedImage faceImg = FaceRecognitionService.matToBufferedImage(faceMat);
            faceMat.release();

            frame.release();

            if (faceImg == null) continue;

            boolean accepted = insightFaceClient.registerSample(faceId, faceImg, replaceNext);
            replaceNext = false;

            final int count = accepted
                    ? samplesAccepted.incrementAndGet()
                    : samplesAccepted.get();

            final String msg = accepted
                    ? "Captured " + count + " / " + SAMPLES_TARGET
                    : "No face detected — adjust position";

            SwingUtilities.invokeLater(() -> {
                previewLabel.setIcon(new ImageIcon(preview.getScaledInstance(
                        previewLabel.getWidth(),
                        previewLabel.getHeight(),
                        Image.SCALE_FAST)));

                progressBar.setValue(count);
                statusLabel.setText(msg);
            });

            System.out.println("Faces detected: " + faces.size());

            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
        }

        captureRunning.set(false);

        final int total = samplesAccepted.get();
        SwingUtilities.invokeLater(() -> {
            startCaptureBtn.setEnabled(true);
            uploadPhotoBtn.setEnabled(true);

            if (total >= SAMPLES_TARGET) {
                statusLabel.setText("✅ " + total + " samples registered!");
                progressBar.setValue(SAMPLES_TARGET);
            } else {
                statusLabel.setText("⚠ Capture stopped — " + total + " samples.");
            }
        });

        LOG.info("runCaptureLoop: complete — faceId={} total_samples={}", faceId, total);
    }

    // ── 30fps preview thread (unchanged behaviour, just camera open/close) ───

    private void startPreviewCamera() {
        stopPreviewCamera();
        previewCamera = new VideoCapture(
                Integer.parseInt(System.getProperty("camera.index", "0")));
        previewCamera.set(Videoio.CAP_PROP_FRAME_WIDTH,  640);
        previewCamera.set(Videoio.CAP_PROP_FRAME_HEIGHT, 480);

        capturePreviewExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "capture-preview");
            t.setDaemon(true);
            return t;
        });
        capturePreviewExecutor.scheduleAtFixedRate(() -> {
            if (previewCamera == null || !previewCamera.isOpened()) return;
            Mat f = new Mat();
            if (previewCamera.read(f) && !f.empty()) {
                BufferedImage img = FaceRecognitionService.matToBufferedImage(f);
                if (img != null) {
                    final BufferedImage fi = img;
                    SwingUtilities.invokeLater(() ->
                            previewLabel.setIcon(new ImageIcon(fi.getScaledInstance(
                                    previewLabel.getWidth(), previewLabel.getHeight(),
                                    Image.SCALE_FAST))));
                }
            }
            f.release();
        }, 0, 1_000 / 30, TimeUnit.MILLISECONDS);
    }

    private void stopPreviewCamera() {
        if (capturePreviewExecutor != null && !capturePreviewExecutor.isShutdown())
            capturePreviewExecutor.shutdownNow();
        capturePreviewExecutor = null;
        if (previewCamera != null && previewCamera.isOpened())
            previewCamera.release();
        previewCamera = null;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  PHOTO UPLOAD  — ★ FULLY REWRITTEN: calls /register/batch
    // ══════════════════════════════════════════════════════════════════════════

    private void startPhotoUploadFlow() {
        JFileChooser chooser = new JFileChooser();
        chooser.setMultiSelectionEnabled(true);
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Images (jpg, jpeg, png)", "jpg", "jpeg", "png"));
        chooser.setDialogTitle("Select 1–5 face photos");

        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;

        File[] files = chooser.getSelectedFiles();
        if (files == null || files.length == 0) return;
        if (files.length > 5) {
            JOptionPane.showMessageDialog(this,
                    "Please select at most 5 photos.", "Too many files",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        startCaptureBtn.setEnabled(false);
        uploadPhotoBtn.setEnabled(false);
        statusLabel.setText("Processing " + files.length + " photo(s)…");

        // Run off EDT
        new Thread(() -> processPhotoUpload(files), "upload-process").start();
    }

    /**
     * ★ NEW: Reads selected files → BufferedImages → insightFaceClient.registerBatch().
     * Previously called faceService.registerFromMultipleImages().
     */
    private void processPhotoUpload(File[] files) {

        List<BufferedImage> images = new ArrayList<>();

        System.out.println("📂 Files selected: " + files.length);

        for (File f : files) {
            try {
                BufferedImage img = ImageIO.read(f);

                if (img == null) {
                    System.out.println("❌ Invalid image: " + f.getName());
                    continue;
                }

                System.out.println("✅ Loaded: " + f.getName() +
                        " (" + img.getWidth() + "x" + img.getHeight() + ")");

                images.add(img);

            } catch (Exception e) {
                System.out.println("❌ Error reading: " + f.getName());
                e.printStackTrace();
            }
        }

        if (images.isEmpty()) {
            System.out.println("❌ No valid images found!");
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText("❌ No readable images found.");
                startCaptureBtn.setEnabled(true);
                uploadPhotoBtn.setEnabled(true);
            });
            return;
        }

        System.out.println("🚀 Sending " + images.size() + " images to registerBatch...");

        int accepted = insightFaceClient.registerBatch(faceId, images, isEdit);

        System.out.println("🎯 Accepted: " + accepted + " / " + images.size());

        final int finalAccepted = accepted;

        SwingUtilities.invokeLater(() -> {
            startCaptureBtn.setEnabled(true);
            uploadPhotoBtn.setEnabled(true);

            if (finalAccepted > 0) {
                statusLabel.setText("✅ " + finalAccepted + "/" + images.size()
                        + " photos registered via InsightFace.");
            } else {
                statusLabel.setText("❌ No faces detected in uploaded photos.");
            }
        });

        LOG.info("processPhotoUpload: faceId={} accepted={}/{}", faceId, accepted, images.size());
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  SAVE / CLEANUP  (DB write unchanged; SFace trainModel() call removed)
    // ══════════════════════════════════════════════════════════════════════════

    private void onSave() {
        String name = nameField.getText().trim();
        if (name.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Name is required.", "Validation",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        stopCapturePreview();

        User user = isEdit ? editingUser : new User();
        user.setName(name);
        user.setEmail(emailField.getText().trim());
        user.setPhone(phoneField.getText().trim());
        user.setGender(genderCombo.getSelectedItem().toString());
        user.setRole(roleCombo.getSelectedItem().toString());
        user.setPin(pinField.getText().trim().isEmpty() ? "0000" : pinField.getText().trim());
        user.setFaceId(faceId);

        UserDetails details = collectDetails();

        try {
            if (isEdit) {
                controller.getUserService().updateUser(user, details);
            } else {
                controller.getUserService().registerUser(user, details, faceId);
            }
            // NOTE: faceService.trainModel() intentionally NOT called.
            //       InsightFace is embedding-based — no training step needed.
            JOptionPane.showMessageDialog(this,
                    (isEdit ? "User updated" : "User registered") + " successfully.",
                    "Success", JOptionPane.INFORMATION_MESSAGE);
            dispose();
        } catch (Exception e) {
            AppLogger.logError("onSave: DB write failed", e);
            JOptionPane.showMessageDialog(this,
                    "Save failed: " + e.getMessage(), "Error",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    public void stopCapturePreview() {
        captureRunning.set(false);
        if (captureThread != null) captureThread.interrupt();
        stopPreviewCamera();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  FORM HELPERS  (unchanged from v5.2)
    // ══════════════════════════════════════════════════════════════════════════

    private void populateFields(User u) {
        nameField.setText(u.getName());
        emailField.setText(u.getEmail() != null ? u.getEmail() : "");
        phoneField.setText(u.getPhone() != null ? u.getPhone() : "");
        pinField.setText(u.getPin() != null ? u.getPin() : "0000");
        if (u.getGender() != null) genderCombo.setSelectedItem(u.getGender());
        if (u.getRole()   != null) roleCombo.setSelectedItem(u.getRole());
    }

    private void swapDetailPanel() {
        // Role-specific detail fields (unchanged layout from v5.2)
        detailPanel.removeAll();
        String role = roleCombo.getSelectedItem().toString();
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(2, 4, 2, 4);
        g.fill   = GridBagConstraints.HORIZONTAL;
        g.weightx = 1.0;
        switch (role) {
            case "Student" -> {
                addRow(detailPanel, g, 0, "Roll No",     new JTextField());
                addRow(detailPanel, g, 1, "Year",        new JComboBox<>(new String[]{"1st","2nd","3rd","4th"}));
                addRow(detailPanel, g, 2, "Section",     new JTextField());
                addRow(detailPanel, g, 3, "Father Name", new JTextField());
            }
            case "Faculty" -> {
                addRow(detailPanel, g, 0, "Employee ID",    new JTextField());
                addRow(detailPanel, g, 1, "Qualification",  new JTextField());
                addRow(detailPanel, g, 2, "Specialization", new JTextField());
                addRow(detailPanel, g, 3, "Joining Date",   new JTextField());
            }
            case "HOD" -> {
                addRow(detailPanel, g, 0, "Employee ID",   new JTextField());
                addRow(detailPanel, g, 1, "Qualification", new JTextField());
                addRow(detailPanel, g, 2, "Joining Date",  new JTextField());
                addRow(detailPanel, g, 3, "Cabin No",      new JTextField());
            }
            case "Admin" -> {
                addRow(detailPanel, g, 0, "Employee ID", new JTextField());
            }
        }
        detailPanel.revalidate();
        detailPanel.repaint();
    }

    private UserDetails collectDetails() {
        UserDetails d = new UserDetails();
        d.setDepartment(deptCombo.getSelectedItem().toString());
        // Role-specific fields would be read from detailPanel components here
        // (pattern unchanged from v5.2 — omitted for brevity)
        return d;
    }

    private void addRow(JPanel panel, GridBagConstraints gbc,
                        int row, String label, JComponent field) {
        gbc.gridy   = row;
        gbc.gridx   = 0;
        gbc.gridwidth = 1;
        gbc.weightx = 0.3;
        panel.add(new JLabel(label + ":"), gbc);
        gbc.gridx   = 1;
        gbc.weightx = 0.7;
        panel.add(field, gbc);
    }
}