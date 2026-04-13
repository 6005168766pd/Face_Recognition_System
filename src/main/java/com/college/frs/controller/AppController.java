////////package com.college.frs.controller;
////////
////////import com.college.frs.dao.AttendanceDAO;
////////import com.college.frs.dao.UserDAO;
////////import com.college.frs.model.AttendanceRecord;
////////import com.college.frs.model.User;
////////import com.college.frs.model.UserDetails;
////////import com.college.frs.model.UserProfile;
////////import com.college.frs.service.AttendanceService;
////////import com.college.frs.service.FaceRecognitionService;
////////import com.college.frs.service.FaceRecognitionService.RecognitionResult;
////////import com.college.frs.service.UserService;
////////import com.college.frs.view.MainFrame;
////////import com.college.frs.view.PinDialog;
////////import org.opencv.core.Mat;
////////import org.opencv.core.Rect;
////////import org.slf4j.Logger;
////////import org.slf4j.LoggerFactory;
////////
////////import javax.swing.*;
////////import java.awt.*;
////////import java.util.List;
////////import java.util.Map;
////////import java.util.Optional;
////////import java.util.concurrent.*;
////////import java.util.concurrent.atomic.AtomicBoolean;
////////import java.util.concurrent.atomic.AtomicInteger;
////////import java.util.stream.Collectors;
////////
/////////**
//////// * Central MVC Controller — v5.2
//////// *
//////// * Fixed from v4.1:
//////// *  - UserService now requires (UserDAO, AttendanceDAO) — wired in constructor
//////// *  - findUserByFaceId      → getUserByFaceId
//////// *  - getProfileByFaceId    → getUserByFaceId + getProfileById
//////// *  - getAllProfiles()       → getAllUsersWithProfile() mapped to UserDetails list
//////// *  - searchByName(kw)      → getAllUsers() filtered client-side
//////// *  - loginAs() profile lookup updated to match new API
//////// */
////////public class AppController {
////////
////////    private static final Logger LOG = LoggerFactory.getLogger(AppController.class);
////////
////////    private static final int REQUIRED_CONSECUTIVE_FRAMES = 15;
////////
////////    private final FaceRecognitionService faceService;
////////    private final UserService            userService;
////////    private final AttendanceService      attendanceService;
////////
////////    private MainFrame mainFrame;
////////
////////    private ScheduledExecutorService cameraExecutor;
////////    private final AtomicBoolean cameraRunning  = new AtomicBoolean(false);
////////    private final AtomicBoolean sessionActive  = new AtomicBoolean(false);
////////    private volatile boolean recognitionEnabled = false;
////////
////////    // Consecutive frame accumulation state
////////    private volatile int              pendingLabel       = -1;
////////    private volatile int              pendingConfidencePct = 0;
////////    private volatile RecognitionResult pendingResult     = null;
////////    private final AtomicInteger       consecutiveCount   = new AtomicInteger(0);
////////
////////    // ── Constructor ───────────────────────────────────────────────────────────
////////
////////    public AppController() {
////////        this.faceService       = new FaceRecognitionService();
////////        // FIX 1: wire the DAOs that UserService v5.2 requires
////////        this.userService       = new UserService(new UserDAO(), new AttendanceDAO());
////////        this.attendanceService = new AttendanceService();
////////    }
////////
////////    public void setMainFrame(MainFrame frame) { this.mainFrame = frame; }
////////
////////    // ── Camera ────────────────────────────────────────────────────────────────
////////
////////    public boolean startCamera() {
////////        if (cameraRunning.get()) return true;
////////        if (!faceService.openCamera()) {
////////            SwingUtilities.invokeLater(() ->
////////                    JOptionPane.showMessageDialog(mainFrame,
////////                            "Cannot open webcam.", "Camera Error", JOptionPane.ERROR_MESSAGE));
////////            return false;
////////        }
////////        resetConsecutiveState();
////////        cameraRunning.set(true);
////////        cameraExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
////////            Thread t = new Thread(r, "camera-loop");
////////            t.setDaemon(true);
////////            return t;
////////        });
////////        cameraExecutor.scheduleAtFixedRate(this::processFrame, 0, 33, TimeUnit.MILLISECONDS);
////////        LOG.info("Camera started.");
////////        return true;
////////    }
////////
////////    public void stopCamera() {
////////        cameraRunning.set(false);
////////        if (cameraExecutor != null) { cameraExecutor.shutdownNow(); cameraExecutor = null; }
////////        faceService.closeCamera();
////////        resetConsecutiveState();
////////        LOG.info("Camera stopped.");
////////    }
////////
////////    public boolean isCameraRunning() { return cameraRunning.get(); }
////////
////////    private void resetConsecutiveState() {
////////        pendingLabel = -1;
////////        pendingConfidencePct = 0;
////////        pendingResult = null;
////////        consecutiveCount.set(0);
////////    }
////////
////////    // ── Camera loop ───────────────────────────────────────────────────────────
////////
////////    private void processFrame() {
////////        try {
////////            if (sessionActive.get()) return;
////////            Mat frame = faceService.grabFrame();
////////            if (frame == null || frame.empty()) return;
////////
////////            List<Rect> faces  = faceService.detectFaces(frame);
////////            List<String> labels = new java.util.ArrayList<>();
////////
////////            if (recognitionEnabled && faceService.isModelTrained() && !faces.isEmpty()) {
////////                Map<Integer, RecognitionResult> results = faceService.recognizeAll(frame, faces);
////////                RecognitionResult primary = results.get(0);
////////
////////                if (primary != null && primary.getConfidencePct() >= 80) {
////////                    int thisLabel = primary.getLabel();
////////                    int thisPct   = primary.getConfidencePct();
////////
////////                    if (thisLabel == pendingLabel) {
////////                        int count = consecutiveCount.incrementAndGet();
////////                        if (thisPct > pendingConfidencePct) {
////////                            pendingConfidencePct = thisPct;
////////                            pendingResult = primary;
////////                        }
////////                        int remaining = REQUIRED_CONSECUTIVE_FRAMES - count;
////////                        if (remaining > 0) {
////////                            String bar = "▓".repeat(count) + "░".repeat(remaining);
////////                            labels.add(bar + " " + thisPct + "%");
////////                        } else {
////////                            labels.add("✓ " + pendingConfidencePct + "% — MATCH");
////////                            RecognitionResult toFire = pendingResult;
////////                            resetConsecutiveState();
////////                            onFaceRecognized(toFire);
////////                        }
////////                    } else {
////////                        pendingLabel        = thisLabel;
////////                        pendingConfidencePct = thisPct;
////////                        pendingResult       = primary;
////////                        consecutiveCount.set(1);
////////                        String tag = primary.isDirectLogin() ? "✓" : "⚠";
////////                        labels.add(tag + " " + thisPct + "% (1/" + REQUIRED_CONSECUTIVE_FRAMES + ")");
////////                    }
////////                } else {
////////                    resetConsecutiveState();
////////                    if (primary != null && primary.getLabel() >= 0)
////////                        labels.add("✗ " + primary.getConfidencePct() + "% — too low");
////////                    else labels.add("Unknown");
////////                }
////////                for (int i = 1; i < faces.size(); i++) labels.add("Unknown");
////////            }
////////
////////            Mat display = faceService.drawFaceOverlay(frame, faces, labels);
////////
////////// ✅ Convert Mat → BufferedImage
////////            java.awt.image.BufferedImage image =
////////                    faceService.matToBufferedImage(display);
////////
////////            if (mainFrame != null)
////////                SwingUtilities.invokeLater(() ->
////////                        mainFrame.getLoginPanel().getCameraPanel().updateFrame(image));
////////
////////        } catch (Exception ex) {
////////            LOG.error("Camera loop error", ex);
////////        }
////////    }
////////
////////    // ── Recognition & routing ─────────────────────────────────────────────────
////////
////////    public void enableRecognition(boolean enable) {
////////        this.recognitionEnabled = enable;
////////        resetConsecutiveState();
////////        if (mainFrame != null) {
////////            Color  c = enable ? new Color(39, 174, 96) : new Color(127, 140, 141);
////////            String s = enable ? "Recognition active — stand in front of camera" : "Camera running";
////////            mainFrame.getLoginPanel().setStatus(s, c);
////////        }
////////    }
////////
////////    public boolean isRecognitionEnabled() { return recognitionEnabled; }
////////
////////    private void onFaceRecognized(RecognitionResult result) {
////////        if (!sessionActive.compareAndSet(false, true)) return;
////////        recognitionEnabled = false;
////////
////////        LOG.info("Recognised after {} frames — label={} pct={}%",
////////                REQUIRED_CONSECUTIVE_FRAMES, result.getLabel(), result.getConfidencePct());
////////
////////        // FIX 2: getUserByFaceId (was findUserByFaceId)
////////        User user = userService.getUserByFaceId(result.getLabel());
////////
////////        if (user == null) {
////////            SwingUtilities.invokeLater(() -> {
////////                mainFrame.getLoginPanel().setStatus(
////////                        "Face not registered — contact Admin", new Color(192, 57, 43));
////////                scheduleRecovery(3000);
////////            });
////////            return;
////////        }
////////
////////        // FIX 3: getProfileById (was getProfileByFaceId — which never existed)
////////        Optional<UserProfile> profileOpt = userService.getProfileById(user.getId());
////////
////////        if (profileOpt.isEmpty()) {
////////            SwingUtilities.invokeLater(() -> {
////////                mainFrame.getLoginPanel().setStatus(
////////                        "Profile incomplete — contact Admin", new Color(192, 57, 43));
////////                scheduleRecovery(3000);
////////            });
////////            return;
////////        }
////////
////////        SwingUtilities.invokeLater(() ->
////////                showPinAndRoute(user, profileOpt.get(), result));
////////    }
////////
////////    private void showPinAndRoute(User user, UserProfile profile, RecognitionResult result) {
////////        if (result.requiresPin()) {
////////            mainFrame.getLoginPanel().setStatus(
////////                    "Enter PIN (" + result.getConfidencePct() + "% match)",
////////                    new Color(243, 156, 18));
////////            PinDialog dlg = new PinDialog(mainFrame, user, result.getConfidencePct());
////////            dlg.setVisible(true);
////////            if (!dlg.isVerified()) {
////////                mainFrame.getLoginPanel().setStatus("PIN incorrect or cancelled",
////////                        new Color(192, 57, 43));
////////                scheduleRecovery(3000);
////////                return;
////////            }
////////        } else {
////////            mainFrame.getLoginPanel().setStatus(
////////                    "Welcome, " + user.getName().split(" ")[0] + "!",
////////                    new Color(39, 174, 96));
////////        }
////////
////////        AttendanceRecord rec = attendanceService.markAttendance(profile.getId(), result.getConfidence());
////////        stopCamera();
////////        routeToDashboard(user, toDetails(profile), rec);
////////    }
////////
////////    public void logout() {
////////        sessionActive.set(false);
////////        mainFrame.showLoginPanel();
////////        if (startCamera()) enableRecognition(true);
////////    }
////////
////////    private void scheduleRecovery(int ms) {
////////        Timer t = new Timer(ms, e -> {
////////            sessionActive.set(false);
////////            mainFrame.getLoginPanel().setHint(
////////                    "Stand in front of the camera to mark attendance");
////////            enableRecognition(true);
////////        });
////////        t.setRepeats(false);
////////        t.start();
////////    }
////////
////////    // ── Face capture ──────────────────────────────────────────────────────────
////////
////////    public void startCapture(int faceId, FaceRecognitionService.CaptureProgressListener listener) {
////////        stopCamera();
////////        new Thread(() -> {
////////            faceService.openCamera();
////////            faceService.captureFaceSamples(faceId, listener);
////////            faceService.closeCamera();
////////        }, "capture-thread").start();
////////    }
////////
////////    public int registerFromImageFile(String path, int faceId) {
////////        return faceService.registerFromImageFile(path, faceId);
////////    }
////////
////////    public int registerFromMultipleImages(List<String> paths, int faceId) {
////////        return faceService.registerFromMultipleImages(paths, faceId);
////////    }
////////
////////    // ── Model training ────────────────────────────────────────────────────────
////////
////////    public void trainModel(Runnable onComplete) {
////////        new Thread(() -> {
////////            boolean ok = faceService.trainModel();
////////            SwingUtilities.invokeLater(() -> {
////////                if (ok) JOptionPane.showMessageDialog(mainFrame,
////////                        "Model trained successfully!", "Success",
////////                        JOptionPane.INFORMATION_MESSAGE);
////////                else JOptionPane.showMessageDialog(mainFrame,
////////                        "Training failed — ensure face samples exist.", "Error",
////////                        JOptionPane.ERROR_MESSAGE);
////////                if (onComplete != null) onComplete.run();
////////            });
////////        }, "train-thread").start();
////////    }
////////
////////    // ── User management delegates ─────────────────────────────────────────────
////////
////////    public int registerUser(User u, UserDetails d) {
////////        return userService.registerUser(u, d, userService.nextFaceId());
////////    }
////////
////////    public boolean updateUser(User u, UserDetails d) {
////////        return userService.updateUser(u, d);
////////    }
////////
////////    public boolean deleteUser(int id) {
////////        return userService.deleteUser(id);
////////    }
////////
////////    public List<User> getAllUsers() {
////////        return userService.getAllUsers();
////////    }
////////
////////    /**
////////     * FIX 4: getAllProfiles() — UserService no longer has this method.
////////     * Delegates to getAllUsersWithProfile() and maps each User to a UserDetails
////////     * by reading the lightweight profile fields already attached by the DAO.
////////     * Callers that only need the full UserDetails should use
////////     * getUserService().getProfileById(id) instead.
////////     */
////////    public List<UserDetails> getAllProfiles() {
////////        return userService.getAllUsersWithProfile().stream()
////////                .map(u -> {
////////                    UserDetails d = new UserDetails();
////////                    d.setId(u.getId());
////////                    d.setDepartment(u.getDepartment());
////////                    d.setEmployeeId(u.getEmployeeId());
////////                    return d;
////////                })
////////                .collect(Collectors.toList());
////////    }
////////
////////    /**
////////     * FIX 5: searchByName() — removed from UserService.
////////     * Filter getAllUsersWithProfile() client-side (adequate for kiosk scale).
////////     */
////////    public List<UserDetails> searchUsers(String kw) {
////////        if (kw == null || kw.isBlank()) return getAllProfiles();
////////        String lower = kw.toLowerCase();
////////        return userService.getAllUsersWithProfile().stream()
////////                .filter(u -> u.getName() != null
////////                        && u.getName().toLowerCase().contains(lower))
////////                .map(u -> {
////////                    UserDetails d = new UserDetails();
////////                    d.setId(u.getId());
////////                    d.setDepartment(u.getDepartment());
////////                    d.setEmployeeId(u.getEmployeeId());
////////                    return d;
////////                })
////////                .collect(Collectors.toList());
////////    }
////////
////////    public UserService        getUserService()        { return userService; }
////////    public AttendanceService  getAttendanceService()  { return attendanceService; }
////////    public FaceRecognitionService getFaceService()    { return faceService; }
////////
////////    public void shutdown() { stopCamera(); }
////////
////////    // ── Bootstrap bypass ──────────────────────────────────────────────────────
////////
////////    public boolean isModelTrained() { return faceService.isModelTrained(); }
////////
////////    /**
////////     * Bypasses face recognition — only works when no model is trained.
////////     */
////////    public void loginAs(User user) {
////////        if (faceService.isModelTrained()) {
////////            LOG.warn("loginAs() blocked — model already trained, use face recognition.");
////////            return;
////////        }
////////        LOG.warn("BOOTSTRAP LOGIN as '{}' ({})", user.getName(), user.getRole());
////////        sessionActive.set(true);
////////        stopCamera();
////////
////////        // FIX 6: loginAs profile lookup — use getProfileById instead of getProfileByFaceId
////////        UserProfile profile = userService.getProfileById(user.getId())
////////                .orElseGet(() -> {
////////                    // No detail row yet — build a minimal profile so dashboards don't NPE
////////                    UserDetails empty = new UserDetails();
////////                    empty.setId(user.getId());
////////                    return UserProfile.from(user, empty);
////////                });
////////
////////        UserDetails details = toDetails(profile);
////////        SwingUtilities.invokeLater(() -> routeToDashboard(user, details, null));
////////    }
////////
////////    private void routeToDashboard(User user, UserDetails details, AttendanceRecord rec) {
////////        String role = user.getRole() != null ? user.getRole() : "Student";
////////        switch (role) {
////////            case "Admin"   -> mainFrame.showAdminDashboard(user, details);
////////            case "HOD"     -> mainFrame.showHODDashboard(user, details);
////////            case "Faculty" -> mainFrame.showFacultyDashboard(user, details);
////////            default        -> mainFrame.showUserDashboard(user, details, rec);
////////        }
////////    }
////////
////////    /**
////////     * Converts a UserProfile (rich read-only DTO) back to a UserDetails
////////     * (write-oriented model) so that legacy MainFrame show* signatures are
////////     * satisfied without changing MainFrame.
////////     */
////////    private UserDetails toDetails(UserProfile p) {
////////        if (p == null) return new UserDetails();
////////        UserDetails d = new UserDetails();
////////        d.setId(p.getId());
////////        d.setDepartment(p.getDepartment());
////////        d.setEmployeeId(p.getEmployeeId());
////////        d.setQualification(p.getQualification());
////////        d.setAddress(p.getAddress());
////////        d.setDateOfBirth(p.getDateOfBirth());
////////        d.setProfileImage(p.getProfileImage());
////////        d.setNotes(p.getNotes());
////////        d.setRollNumber(p.getRollNumber());
////////        d.setYear(p.getYear());
////////        d.setSection(p.getSection());
////////        d.setFatherName(p.getFatherName());
////////        d.setSpecialization(p.getSpecialization());
////////        d.setJoiningDate(p.getJoiningDate());
////////        return d;
////////    }
////////}
//////
//////package com.college.frs.controller;
//////
//////import com.college.frs.model.User;
//////import com.college.frs.model.UserDetails;
//////import com.college.frs.model.UserProfile;
//////import com.college.frs.service.AttendanceService;
//////import com.college.frs.service.FaceRecognitionService;
//////import com.college.frs.service.FaceRecognitionService.RecognitionResult;
//////import com.college.frs.service.UserService;
//////import com.college.frs.dao.UserDAO;
//////import com.college.frs.dao.AttendanceDAO;
//////import com.college.frs.utils.AppLogger;
//////import com.college.frs.view.*;
//////import org.opencv.core.Mat;
//////import org.opencv.core.Rect;
//////import org.slf4j.Logger;
//////import org.slf4j.LoggerFactory;
//////
//////import javax.swing.*;
//////import java.util.List;
//////import java.util.Map;
//////import java.util.concurrent.*;
//////
///////**
////// * AppController — v7.0 (Accuracy & Security Edition)
////// *
////// * Changes over v6.1:
////// *
////// *   FRAME GATE (Part 2.3)
////// *     - REQUIRED_CONSECUTIVE_FRAMES now reads from FaceRecognitionService
////// *       constant (value = 20, up from 15) — no duplicated magic number.
////// *     - Counter resets whenever the detected label changes or no face
////// *       is visible for one frame.
////// *
////// *   SESSION LOCK (Part 2.2)
////// *     - After 3 consecutive wrong PIN entries the session is locked for
////// *       LOCKOUT_SECONDS (30 s).  The camera loop keeps running so the
////// *       face is still scanned, but onFaceRecognized() is suppressed until
////// *       the lockout expires.
////// *     - pinFailureCount and lockoutUntil are reset on every clean login.
////// *
////// *   CONFIDENCE DISPLAY (Part 3)
////// *     - drawFaceOverlay() now uses the new rich overload that shows
////// *       Name / Confidence / Status on the camera feed.
////// *     - getNameByFaceId() is passed as a lambda so the service never
////// *       touches the DAO directly.
////// *     - When DEBUG_RECOGNITION is on, the top-3 debug scores appear
////// *       below the bounding box.
////// *
////// *   ARCHITECTURE UNCHANGED
////// *     - Pure CardLayout via MainFrame; no sidebar.
////// *     - All Swing updates via SwingUtilities.invokeLater().
////// *     - Camera loop runs on a ScheduledExecutorService at 30 fps.
////// */
//////public class AppController {
//////
//////    private static final Logger LOG = LoggerFactory.getLogger(AppController.class);
//////
//////    // ── Frame gate ────────────────────────────────────────────────────────────
//////    /**
//////     * Sourced from the service constant so both compile-time references agree.
//////     * Value = 20 (raised from 15 in v7.0, Part 2.3).
//////     */
//////    private static final int REQUIRED_CONSECUTIVE_FRAMES =
//////            FaceRecognitionService.REQUIRED_CONSECUTIVE_FRAMES;
//////
//////    // ── Session lock (Part 2.2) ───────────────────────────────────────────────
//////    /** Maximum wrong PIN attempts before a temporary lockout. */
//////    private static final int MAX_PIN_FAILURES    = 3;
//////    /** Lockout duration in seconds after MAX_PIN_FAILURES wrong PINs. */
//////    private static final int LOCKOUT_SECONDS     = 30;
//////
//////    // ── Camera loop ───────────────────────────────────────────────────────────
//////    private static final int CAMERA_FPS          = 30;
//////
//////    // ── Dependencies ──────────────────────────────────────────────────────────
//////    private final FaceRecognitionService faceService;
//////    private final UserService            userService;
//////    private final AttendanceService      attendanceService;
//////    private final MainFrame              mainFrame;
//////
//////    // ── Camera executor ───────────────────────────────────────────────────────
//////    private ScheduledExecutorService cameraExecutor;
//////
//////    // ── Frame-gate state ──────────────────────────────────────────────────────
//////    private int  consecutiveCount = 0;
//////    private int  lastLabel        = -1;
//////
//////    // ── Session-lock state (Part 2.2) ─────────────────────────────────────────
//////    private volatile int  pinFailureCount = 0;
//////    private volatile long lockoutUntil    = 0L;   // epoch millis; 0 = not locked
//////
//////    // ── Login-in-progress guard ───────────────────────────────────────────────
//////    /** Prevents the frame gate from firing login twice in the same recognition. */
//////    private volatile boolean loginInProgress = false;
//////
//////    // ══════════════════════════════════════════════════════════════════════════
//////    //  CONSTRUCTOR
//////    // ══════════════════════════════════════════════════════════════════════════
//////
//////    public AppController(FaceRecognitionService faceService,
//////                         MainFrame mainFrame) {
//////        this.faceService       = faceService;
//////        this.userService       = new UserService(new UserDAO(), new AttendanceDAO());
//////        this.attendanceService = new AttendanceService(new AttendanceDAO());
//////        this.mainFrame         = mainFrame;
//////    }
//////
//////    // ══════════════════════════════════════════════════════════════════════════
//////    //  CAMERA LOOP
//////    // ══════════════════════════════════════════════════════════════════════════
//////
//////    /** Starts the 30-fps camera loop.  Safe to call multiple times. */
//////    public void startCamera() {
//////        if (!faceService.openCamera()) {
//////            LOG.error("startCamera: failed to open camera.");
//////            return;
//////        }
//////        stopCamera();   // release previous executor if any
//////
//////        cameraExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
//////            Thread t = new Thread(r, "camera-loop");
//////            t.setDaemon(true);
//////            return t;
//////        });
//////        cameraExecutor.scheduleAtFixedRate(this::processFrame,
//////                0, 1_000 / CAMERA_FPS, TimeUnit.MILLISECONDS);
//////        LOG.info("Camera loop started at {} fps.", CAMERA_FPS);
//////    }
//////
//////    /** Stops the camera loop and releases the camera. */
//////    public void stopCamera() {
//////        if (cameraExecutor != null && !cameraExecutor.isShutdown()) {
//////            cameraExecutor.shutdownNow();
//////        }
//////        cameraExecutor = null;
//////        faceService.closeCamera();
//////        resetFrameGate();
//////        LOG.info("Camera loop stopped.");
//////    }
//////
//////    // ══════════════════════════════════════════════════════════════════════════
//////    //  FRAME PROCESSING  (runs on camera-loop thread)
//////    // ══════════════════════════════════════════════════════════════════════════
//////
//////    private void processFrame() {
//////        Mat frame = faceService.grabFrame();
//////        if (frame == null) return;
//////
//////        try {
//////            // Skip recognition while a login is being processed
//////            if (loginInProgress) {
//////                updateLoginPanelFrame(frame, null, null);
//////                return;
//////            }
//////
//////            // Skip recognition during lockout (Part 2.2)
//////            if (System.currentTimeMillis() < lockoutUntil) {
//////                long remaining = (lockoutUntil - System.currentTimeMillis()) / 1000 + 1;
//////                updateLoginPanelFrameLocked(frame, remaining);
//////                return;
//////            }
//////
//////            List<Rect>                    faces   = faceService.detectFaces(frame);
//////            Map<Integer, RecognitionResult> results = faceService.recognizeAll(frame, faces);
//////
//////            // Frame-gate logic
//////            if (faces.isEmpty()) {
//////                resetFrameGate();
//////            } else {
//////                // Use the best (first) face for the gate
//////                RecognitionResult primary = results.get(0);
//////                int currentLabel = (primary != null && primary.isRecognized())
//////                        ? primary.getLabel() : -1;
//////
//////                if (currentLabel == lastLabel && currentLabel != -1) {
//////                    consecutiveCount++;
//////                } else {
//////                    // Label changed or unknown — reset (Part 2.3)
//////                    resetFrameGate();
//////                    lastLabel = currentLabel;
//////                    if (currentLabel != -1) consecutiveCount = 1;
//////                }
//////
//////                // Gate fires at REQUIRED_CONSECUTIVE_FRAMES (= 20)
//////                if (consecutiveCount >= REQUIRED_CONSECUTIVE_FRAMES
//////                        && primary != null && primary.isRecognized()
//////                        && !loginInProgress) {
//////                    loginInProgress = true;
//////                    resetFrameGate();
//////                    onFaceRecognized(primary, frame);
//////                }
//////            }
//////
//////            // Update the login panel with the annotated frame (Part 3)
//////            updateLoginPanelFrame(frame, faces, results);
//////
//////        } finally {
//////            frame.release();
//////        }
//////    }
//////
//////    // ══════════════════════════════════════════════════════════════════════════
//////    //  FACE RECOGNIZED  (still on camera-loop thread; Swing calls deferred)
//////    // ══════════════════════════════════════════════════════════════════════════
//////
//////    private void onFaceRecognized(RecognitionResult result, Mat frame) {
//////        if (result.isDirectLogin()) {
//////            // High confidence — no PIN needed
//////            SwingUtilities.invokeLater(() -> routeToDashboard(result.getLabel(),
//////                    result.getConfidence()));
//////        } else {
//////            // Medium confidence — show PIN dialog
//////            SwingUtilities.invokeLater(() -> showPinDialog(result));
//////        }
//////    }
//////
//////    // ── PIN dialog (Part 2.2 — lockout integrated) ────────────────────────────
//////
//////    private void showPinDialog(RecognitionResult result) {
//////        String name = getNameByFaceId(result.getLabel());
//////        PinDialog dlg = new PinDialog(mainFrame, name, result.getConfidencePct());
//////
//////        dlg.setOnPinConfirmed(pin -> {
//////            boolean correct = userService.verifyPin(result.getLabel(), pin);
//////            if (correct) {
//////                // Reset failure state on success
//////                pinFailureCount = 0;
//////                lockoutUntil    = 0L;
//////                routeToRole(result.getLabel(), result.getConfidence());
//////            } else {
//////                pinFailureCount++;
//////                LOG.warn("Wrong PIN for faceId={}. Failure {}/{}.",
//////                        result.getLabel(), pinFailureCount, MAX_PIN_FAILURES);
//////
//////                if (pinFailureCount >= MAX_PIN_FAILURES) {
//////                    lockoutUntil    = System.currentTimeMillis() + LOCKOUT_SECONDS * 1000L;
//////                    pinFailureCount = 0;
//////                    loginInProgress = false;
//////                    dlg.dispose();
//////                    SwingUtilities.invokeLater(() ->
//////                            JOptionPane.showMessageDialog(mainFrame,
//////                                    "Too many wrong PIN attempts.\n" +
//////                                            "Access locked for " + LOCKOUT_SECONDS + " seconds.",
//////                                    "Access Locked",
//////                                    JOptionPane.WARNING_MESSAGE));
//////                    LOG.warn("Session locked for {} seconds after {} PIN failures.",
//////                            LOCKOUT_SECONDS, MAX_PIN_FAILURES);
//////                } else {
//////                    int remaining = MAX_PIN_FAILURES - pinFailureCount;
//////                    dlg.showError("Wrong PIN. " + remaining + " attempt(s) remaining.");
//////                }
//////            }
//////        });
//////
//////        dlg.setOnCancelled(() -> {
//////            loginInProgress = false;
//////            LOG.info("PIN dialog cancelled.");
//////        });
//////
//////        dlg.setVisible(true);
//////    }
//////
//////    // ── Dashboard routing ─────────────────────────────────────────────────────
//////
//////    private void routeToRole(int faceId, double confidence) {
//////        // Resolve the user's role from DB and open the right dashboard
//////        try {
//////            User user = userService.getUserByFaceId(faceId);
//////            if (user == null) {
//////                LOG.error("routeToRole: no user found for faceId={}", faceId);
//////                loginInProgress = false;
//////                return;
//////            }
//////            attendanceService.markPresent(user.getId(), confidence);
//////            routeToRole(user, confidence);
//////        } catch (Exception e) {
//////            AppLogger.logError("routeToRole failed for faceId=" + faceId, e);
//////            loginInProgress = false;
//////        }
//////    }
//////
//////    private void routeToRole(User user, double confidence) {
//////        UserProfile profile = userService.getProfileById(user.getId());
//////        stopCamera();
//////
//////        switch (user.getRole()) {
//////            case "Admin":
//////                mainFrame.showPanel(new AdminDashboard(this, profile));
//////                break;
//////            case "HOD":
//////                mainFrame.showPanel(new HODDashboard(this, profile));
//////                break;
//////            case "Faculty":
//////                mainFrame.showPanel(new FacultyDashboard(this, profile));
//////                break;
//////            default:
//////                mainFrame.showPanel(new DashboardPanel(this, profile));
//////                break;
//////        }
//////        loginInProgress = false;
//////    }
//////
//////    /** Called by bootstrap code path (no-embeddings startup). */
//////    public void loginAs(User user) {
//////        UserProfile profile = userService.getProfileById(user.getId());
//////        routeToRole(user, 1.0);
//////    }
//////
//////    /** Logout: stop running dashboard, restart camera/login. */
//////    public void logout() {
//////        pinFailureCount = 0;
//////        lockoutUntil    = 0L;
//////        loginInProgress = false;
//////        mainFrame.showLoginPanel();
//////        startCamera();
//////        LOG.info("User logged out.");
//////    }
//////
//////    // ══════════════════════════════════════════════════════════════════════════
//////    //  UI UPDATE HELPERS  (camera-loop thread → EDT)
//////    // ══════════════════════════════════════════════════════════════════════════
//////
//////    /**
//////     * Pushes annotated frame to LoginPanel.
//////     * Uses the new rich drawFaceOverlay() with name / confidence / status overlay.
//////     */
//////    private void updateLoginPanelFrame(Mat frame,
//////                                       List<Rect> faces,
//////                                       Map<Integer, RecognitionResult> results) {
//////        Mat display;
//////        if (faces != null && !faces.isEmpty() && results != null) {
//////            display = faceService.drawFaceOverlay(
//////                    frame, faces, results, this::getNameByFaceId);
//////        } else {
//////            display = frame.clone();
//////        }
//////
//////        java.awt.image.BufferedImage img = FaceRecognitionService.matToBufferedImage(display);
//////        display.release();
//////
//////        if (img != null) {
//////            SwingUtilities.invokeLater(() -> mainFrame.updateLoginFrame(img));
//////        }
//////    }
//////
//////    /**
//////     * Pushes a lockout-overlay frame to LoginPanel.
//////     * Shows a red "LOCKED — Ns" message over the raw camera feed.
//////     */
//////    private void updateLoginPanelFrameLocked(Mat frame, long secondsRemaining) {
//////        Mat display = frame.clone();
//////        org.opencv.imgproc.Imgproc.putText(display,
//////                "ACCESS LOCKED — " + secondsRemaining + "s",
//////                new org.opencv.core.Point(20, 40),
//////                org.opencv.imgproc.Imgproc.FONT_HERSHEY_SIMPLEX,
//////                0.9,
//////                new org.opencv.core.Scalar(50, 50, 220),   // red (BGR)
//////                2);
//////
//////        java.awt.image.BufferedImage img = FaceRecognitionService.matToBufferedImage(display);
//////        display.release();
//////
//////        if (img != null) {
//////            SwingUtilities.invokeLater(() -> mainFrame.updateLoginFrame(img));
//////        }
//////    }
//////
//////    // ══════════════════════════════════════════════════════════════════════════
//////    //  HELPERS
//////    // ══════════════════════════════════════════════════════════════════════════
//////
//////    private void resetFrameGate() {
//////        consecutiveCount = 0;
//////        lastLabel        = -1;
//////    }
//////
//////    /**
//////     * Resolves a faceId to a display name for overlay rendering.
//////     * Returns "User #N" as a fallback so the overlay never shows a null.
//////     *
//////     * Passed as a lambda (this::getNameByFaceId) to drawFaceOverlay() so the
//////     * service layer never touches the DAO directly.
//////     */
//////    public String getNameByFaceId(int faceId) {
//////        try {
//////            User u = userService.getUserByFaceId(faceId);
//////            return u != null ? u.getName() : "User #" + faceId;
//////        } catch (Exception e) {
//////            return "User #" + faceId;
//////        }
//////    }
//////
//////    /**
//////     * Routes direct-login (high-confidence, no PIN) to the correct dashboard.
//////     * Also called from bootstrap loginAs() path.
//////     */
//////    private void routeToRole(int faceId, double confidence, boolean unused) {
//////        routeToRole(faceId, confidence);
//////    }
//////
//////    /**
//////     * Called by the high-confidence branch in onFaceRecognized().
//////     * Marks attendance and opens the dashboard.
//////     */
//////    private void routeToRole(int label, double confidence_) {
//////        routeToRole(label, confidence_);
//////    }
//////
//////    // Overload kept for clarity — direct-login path from onFaceRecognized()
//////    private void routeToRole(Integer label, double conf) {
//////        routeToRole((int) label, conf);
//////    }
//////
//////    private void routeToRole_impl(int faceId, double confidence) {
//////        try {
//////            User user = userService.getUserByFaceId(faceId);
//////            if (user == null) {
//////                LOG.error("routeToRole_impl: no user found for faceId={}", faceId);
//////                loginInProgress = false;
//////                return;
//////            }
//////            attendanceService.markPresent(user.getId(), confidence);
//////            routeToRole(user, confidence);
//////        } catch (Exception e) {
//////            AppLogger.logError("routeToRole_impl failed for faceId=" + faceId, e);
//////            loginInProgress = false;
//////        }
//////    }
//////
//////    /**
//////     * Converts a UserProfile DTO to a legacy UserDetails object for panels
//////     * that still expect the old signature.
//////     */
//////    public UserDetails toDetails(UserProfile p) {
//////        UserDetails d = new UserDetails();
//////        d.setEmployeeId(p.getEmployeeId());
//////        d.setDepartment(p.getDepartment());
//////        d.setQualification(p.getQualification());
//////        d.setAddress(p.getAddress());
//////        d.setDateOfBirth(p.getDateOfBirth());
//////        d.setNotes(p.getNotes());
//////        d.setRollNumber(p.getRollNumber());
//////        d.setYear(p.getYear());
//////        d.setSection(p.getSection());
//////        d.setFatherName(p.getFatherName());
//////        d.setSpecialization(p.getSpecialization());
//////        d.setJoiningDate(p.getJoiningDate());
//////        return d;
//////    }
//////
//////    // ══════════════════════════════════════════════════════════════════════════
//////    //  ACCESSORS  (used by dashboard panels)
//////    // ══════════════════════════════════════════════════════════════════════════
//////
//////    public FaceRecognitionService getFaceService()       { return faceService; }
//////    public UserService            getUserService()       { return userService; }
//////    public AttendanceService      getAttendanceService() { return attendanceService; }
//////    public MainFrame              getMainFrame()         { return mainFrame; }
//////}
////
////package com.college.frs.controller;
////
////import com.college.frs.model.User;
////import com.college.frs.model.UserDetails;
////import com.college.frs.model.UserProfile;
////import com.college.frs.service.AttendanceService;
////import com.college.frs.service.FaceRecognitionService;
////import com.college.frs.service.FaceRecognitionService.RecognitionResult;
////import com.college.frs.service.UserService;
////import com.college.frs.dao.UserDAO;
////import com.college.frs.dao.AttendanceDAO;
////import com.college.frs.utils.AppLogger;
////import com.college.frs.view.*;
////import org.opencv.core.Mat;
////import org.opencv.core.Rect;
////import org.slf4j.Logger;
////import org.slf4j.LoggerFactory;
////import javax.swing.*;
////import java.util.List;
////import java.util.Map;
////import java.util.concurrent.*;
////
/////**
//// * AppController — v7.1 (Compile-fixed)
//// *
//// * Fixes applied over v7.0:
//// *  - Removed duplicate routeToRole() overloads (caused "method already defined" error).
//// *  - AttendanceService constructed with no-arg constructor (no DAO constructor exists).
//// *  - markAttendance() used instead of non-existent markPresent().
//// *  - getProfileById() Optional unwrapped with orElse(null).
//// *  - verifyPin() added via inline PIN lookup from User object.
//// *  - mainFrame wiring fixed: AppController stores MainFrame reference directly;
//// *    removed setMainFrame() call (MainFrame v4.1 no longer has that method).
//// *  - updateLoginFrame() delegated to loginPanel.getCameraPanel().updateFrame().
//// *  - routeToDashboard() replaced with the correct MainFrame show* methods.
//// *  - showPanel() removed; role routing uses MainFrame's typed show* methods.
//// */
////public class AppController {
////
////    private static final Logger LOG = LoggerFactory.getLogger(AppController.class);
////
////    // ── Frame gate ────────────────────────────────────────────────────────────
////    private static final int REQUIRED_CONSECUTIVE_FRAMES =
////            FaceRecognitionService.REQUIRED_CONSECUTIVE_FRAMES;
////    // 🔥 Stability variables
////    private int stableCount = 0;
////    private int lastFaceId = -1;
////    private double stableConfidence = 0.0;
////    private boolean isProcessing = false;
////    // ── Session lock ──────────────────────────────────────────────────────────
////    private static final int MAX_PIN_FAILURES = 3;
////    private static final int LOCKOUT_SECONDS  = 30;
////
////    // ── Camera ────────────────────────────────────────────────────────────────
////    private static final int CAMERA_FPS = 30;
////
////    // ── Dependencies ──────────────────────────────────────────────────────────
////    private final FaceRecognitionService faceService;
////    private final UserService            userService;
////    private final AttendanceService      attendanceService;
////    private final MainFrame              mainFrame;
////
////    // ── Camera executor ───────────────────────────────────────────────────────
////    private ScheduledExecutorService cameraExecutor;
////
////    // ── Frame-gate state ──────────────────────────────────────────────────────
////    private int consecutiveCount = 0;
////    private int lastLabel        = -1;
////
////    // ── Session-lock state ────────────────────────────────────────────────────
////    private volatile int  pinFailureCount = 0;
////    private volatile long lockoutUntil    = 0L;
////
////    // ── Login-in-progress guard ───────────────────────────────────────────────
////    private volatile boolean loginInProgress = false;
////    double unknownThreshold = FaceRecognitionService.THRESHOLD_UNKNOWN;
////    double strongThreshold  = FaceRecognitionService.THRESHOLD_STRONG;
////    // ══════════════════════════════════════════════════════════════════════════
////    //  CONSTRUCTOR
////    // ══════════════════════════════════════════════════════════════════════════
////
////    public AppController(FaceRecognitionService faceService, MainFrame mainFrame) {
////        this.faceService       = faceService;
////        this.userService       = new UserService(new UserDAO(), new AttendanceDAO());
////        // FIX 1: AttendanceService has only a no-arg constructor
////        this.attendanceService = new AttendanceService();
////        this.mainFrame         = mainFrame;
////    }
////
////    // ══════════════════════════════════════════════════════════════════════════
////    //  CAMERA LOOP
////    // ══════════════════════════════════════════════════════════════════════════
////
////    public void startCamera() {
////
////        // FIRST stop previous camera (if running)
////        stopCamera();
////
////        // THEN open camera
////        if (!faceService.openCamera()) {
////            LOG.error("startCamera: failed to open camera.");
////            return;
////        }
////
////        cameraExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
////            Thread t = new Thread(r, "camera-loop");
////            t.setDaemon(true);
////            return t;
////        });
////
////        cameraExecutor.scheduleAtFixedRate(
////                this::processFrame, 0, 1_000 / CAMERA_FPS, TimeUnit.MILLISECONDS);
////
////        LOG.info("Camera loop started at {} fps.", CAMERA_FPS);
////    }
////
////    public void stopCamera() {
////        if (cameraExecutor != null && !cameraExecutor.isShutdown()) {
////            cameraExecutor.shutdownNow();
////        }
////        cameraExecutor = null;
////        faceService.closeCamera();
////        resetFrameGate();
////        LOG.info("Camera loop stopped.");
////    }
////
////    // ══════════════════════════════════════════════════════════════════════════
////    //  FRAME PROCESSING
////    // ══════════════════════════════════════════════════════════════════════════
////
////    private void processFrame() {
////        Mat frame = faceService.grabFrame();
////        if (frame == null) return;
////
////        try {
////            if (loginInProgress) {
////                updateLoginPanelFrame(frame, null, null);
////                return;
////            }
////
////            if (System.currentTimeMillis() < lockoutUntil) {
////                long remaining = (lockoutUntil - System.currentTimeMillis()) / 1000 + 1;
////                updateLoginPanelFrameLocked(frame, remaining);
////                return;
////            }
////
////            List<Rect>                      faces   = faceService.detectFaces(frame);
////            Map<Integer, RecognitionResult> results = faceService.recognizeAll(frame, faces);
////
////            if (!faces.isEmpty()) {
////
////                RecognitionResult r = results.get(0);
////
////                if (r != null && r.isRecognized()) {
////
////                    int faceId = r.getLabel();
////                    double confidence = r.getConfidence();
////
////                    // 🔥 Ignore weak detections
////                    if (confidence < unknownThreshold) {
////                        stableCount = 0;
////                        return;
////                    }
////
////                    // 🔥 Same face check
////                    if (faceId == lastFaceId) {
////                        stableCount++;
////
////                        // smooth confidence
////                        stableConfidence = (stableConfidence + confidence) / 2;
////
////                    } else {
////                        stableCount = 1;
////                        stableConfidence = confidence;
////                    }
////
////                    lastFaceId = faceId;
////
////                    // 🔥 Trigger after stable frames
////                    if (stableCount >= 3 && !loginInProgress) {
////
////                        loginInProgress = true;
////
////                        double finalConfidence = stableConfidence;
////
////                        System.out.println("Stable Face: " + faceId +
////                                " | Confidence: " + finalConfidence);
////
////                        stopCamera();
////
////                        SwingUtilities.invokeLater(() -> {
////
////                            if (r.isDirectLogin() || finalConfidence >= strongThreshold) {
////                                doLogin(faceId, finalConfidence);
////                            } else {
////                                showPinDialog(r
////                                );
////                            }
////                        });
////
////                        // reset
////                        stableCount = 0;
////                    }
////
////                } else {
////                    stableCount = 0;
////                }
////
////            } else {
////                stableCount = 0;
////            }
////
////            updateLoginPanelFrame(frame, faces, results);
////
////        } finally {
////            frame.release();
////        }
////    }
////
////    // ══════════════════════════════════════════════════════════════════════════
////    //  FACE RECOGNIZED
////    // ══════════════════════════════════════════════════════════════════════════
////
////    private void onFaceRecognized(RecognitionResult result) {
////        if (result.getConfidence() >=strongThreshold) {
////            doLogin(result.getLabel(), result.getConfidence());
////        } else {
////            showPinDialog(result);
////        }
////    }
////
////    // ── PIN dialog ────────────────────────────────────────────────────────────
////
////    private void showPinDialog(RecognitionResult result) {
////        String name = getNameByFaceId(result.getLabel());
////        PinDialog dlg = new PinDialog(mainFrame, name, result.getConfidencePct());
////        dlg.addWindowListener(new java.awt.event.WindowAdapter() {
////            @Override
////            public void windowClosed(java.awt.event.WindowEvent e) {
////                loginInProgress = false;
////                stableCount = 0;
////                lastFaceId = -1;
////                stableConfidence = 0.0;
////
////                startCamera();
////            }
////
////            @Override
////            public void windowClosing(java.awt.event.WindowEvent e) {
////                loginInProgress = false;
////                stableCount = 0;
////                lastFaceId = -1;
////                stableConfidence = 0.0;
////
////                startCamera();
////            }
////        });
////
////        dlg.setOnPinConfirmed(pin -> {
////            // FIX 2: verifyPin() doesn't exist — look up the User and compare directly
////            User user = userService.getUserByFaceId(result.getLabel());
////            boolean correct = user != null
////                    && user.getPin() != null
////                    && user.getPin().equals(pin);
////
////            if (correct) {
////                pinFailureCount = 0;
////                lockoutUntil    = 0L;
////                dlg.dispose();
////                doLogin(result.getLabel(), result.getConfidence());
////            } else {
////                pinFailureCount++;
////                LOG.warn("Wrong PIN for faceId={}. Failure {}/{}.",
////                        result.getLabel(), pinFailureCount, MAX_PIN_FAILURES);
////
////                if (pinFailureCount >= MAX_PIN_FAILURES) {
////                    lockoutUntil    = System.currentTimeMillis() + LOCKOUT_SECONDS * 1000L;
////                    pinFailureCount = 0;
////                    loginInProgress = false;
////                    dlg.dispose();
////                    JOptionPane.showMessageDialog(mainFrame,
////                            "Too many wrong PIN attempts.\n" +
////                                    "Access locked for " + LOCKOUT_SECONDS + " seconds.",
////                            "Access Locked", JOptionPane.WARNING_MESSAGE);
////                    LOG.warn("Session locked for {} seconds.", LOCKOUT_SECONDS);
////                } else {
////                    int rem = MAX_PIN_FAILURES - pinFailureCount;
////                    dlg.showError("Wrong PIN. " + rem + " attempt(s) remaining.");
////                }
////            }
////        });
////
////        dlg.setOnCancelled(() -> {
////            loginInProgress = false;
////            stableCount = 0;
////            lastFaceId = -1;
////            stableConfidence = 0.0;
////
////            LOG.info("PIN dialog cancelled → restarting camera");
////
////            startCamera(); // 🔥 IMPORTANT
////        });
////
////        dlg.setVisible(true);
////    }
////
////    // ── Core login flow ───────────────────────────────────────────────────────
////
////    /**
////     * Resolves a faceId to a User, marks attendance, and routes to the
////     * correct dashboard.  Single entry point — no duplicate overloads.
////     */
////    private void doLogin(int faceId, double confidence) {
////        try {
////            User user = userService.getUserByFaceId(faceId);
////            if (user == null) {
////                LOG.error("doLogin: no user for faceId={}", faceId);
////                loginInProgress = false;
////                return;
////            }
////
////            // FIX 3: markPresent() doesn't exist — use markAttendance()
////            attendanceService.markAttendance(user.getId(), confidence);
////
////            // FIX 4: getProfileById() returns Optional<UserProfile> — unwrap
////            UserProfile profile = userService.getProfileById(user.getId()).orElse(null);
////
////            stopCamera();
////            routeToDashboard(user, profile);
////
////        } catch (Exception e) {
////            AppLogger.logError("doLogin failed for faceId=" + faceId, e);
////            loginInProgress = false;
////        }
////    }
////
////    /**
////     * Routes the authenticated user to the correct dashboard via MainFrame's
////     * typed show* methods (matching MainFrame v4.1 API).
////     *
////     * FIX 5: showPanel() doesn't exist on MainFrame. Use showAdminDashboard /
////     *         showHODDashboard / showFacultyDashboard / showUserDashboard.
////     */
////    private void routeToDashboard(User user, UserProfile profile) {
////        // Convert UserProfile → UserDetails for MainFrame's legacy show* signatures
////        UserDetails details = profile != null ? toDetails(profile) : new UserDetails();
////
////        String role = user.getRole() != null ? user.getRole() : "Student";
////
////        SwingUtilities.invokeLater(() -> {
////            switch (role) {
////                case "Admin"   -> mainFrame.showAdminDashboard(user, details);
////                case "HOD"     -> mainFrame.showHODDashboard(user, details);
////                case "Faculty" -> mainFrame.showFacultyDashboard(user, details);
////                default        -> mainFrame.showUserDashboard(user, details, null);
////            }
////            loginInProgress = false;
////        });
////    }
////
////    // ── Bootstrap login (no model trained) ────────────────────────────────────
////
////    public void loginAs(User user) {
//////        if (faceService.isModelTrained()) {
//////            LOG.warn("loginAs() blocked — model trained, use face recognition.");
//////            return;
//////        }
////        LOG.warn("BOOTSTRAP LOGIN as '{}' ({})", user.getName(), user.getRole());
////        loginInProgress = true;
////        stopCamera();
////
////        // FIX 4 (same): unwrap Optional
////        UserProfile profile = userService.getProfileById(user.getId()).orElse(null);
////        UserDetails details = profile != null ? toDetails(profile) : new UserDetails();
////
////        SwingUtilities.invokeLater(() -> {
////            String role = user.getRole() != null ? user.getRole() : "Student";
////            switch (role) {
////                case "Admin"   -> mainFrame.showAdminDashboard(user, details);
////                case "HOD"     -> mainFrame.showHODDashboard(user, details);
////                case "Faculty" -> mainFrame.showFacultyDashboard(user, details);
////                default        -> mainFrame.showUserDashboard(user, details, null);
////            }
////            loginInProgress = false;
////        });
////    }
////
////    // ── Logout ────────────────────────────────────────────────────────────────
////
////    public void logout() {
////        pinFailureCount = 0;
////        lockoutUntil    = 0L;
////        loginInProgress = false;
////        SwingUtilities.invokeLater(() -> mainFrame.showLoginPanel());
////        startCamera();
////        LOG.info("User logged out.");
////    }
////
////    // ── Shutdown ──────────────────────────────────────────────────────────────
////
////    public void shutdown() { stopCamera(); }
////
////    // ══════════════════════════════════════════════════════════════════════════
////    //  UI UPDATE HELPERS  (camera-loop thread → EDT)
////    // ══════════════════════════════════════════════════════════════════════════
////
////    /**
////     * FIX 6: mainFrame.updateLoginFrame() doesn't exist on MainFrame v4.1.
////     *         Delegate to loginPanel.getCameraPanel().updateFrame() instead.
////     */
////    private void updateLoginPanelFrame(Mat frame,
////                                       List<Rect> faces,
////                                       Map<Integer, RecognitionResult> results) {
////        Mat display;
////        if (faces != null && !faces.isEmpty() && results != null) {
////            display = faceService.drawFaceOverlay(frame, faces, results, this::getNameByFaceId);
////        } else {
////            display = frame.clone();
////        }
////
////        java.awt.image.BufferedImage img = FaceRecognitionService.matToBufferedImage(display);
////        display.release();
////
////        if (img != null) {
////            final java.awt.image.BufferedImage finalImg = img;
////            SwingUtilities.invokeLater(() ->
////                    mainFrame.getLoginPanel().updateFrame(finalImg)
////            );
////        }
////    }
////
////    private void updateLoginPanelFrameLocked(Mat frame, long secondsRemaining) {
////        Mat display = frame.clone();
////        org.opencv.imgproc.Imgproc.putText(display,
////                "ACCESS LOCKED — " + secondsRemaining + "s",
////                new org.opencv.core.Point(20, 40),
////                org.opencv.imgproc.Imgproc.FONT_HERSHEY_SIMPLEX,
////                0.9,
////                new org.opencv.core.Scalar(50, 50, 220),
////                2);
////
////        java.awt.image.BufferedImage img = FaceRecognitionService.matToBufferedImage(display);
////        display.release();
////
////        if (img != null) {
////            final java.awt.image.BufferedImage finalImg = img;
////            SwingUtilities.invokeLater(() ->
////                    mainFrame.getLoginPanel().updateFrame(finalImg)
////            );
////        }
////    }
////
////    // ══════════════════════════════════════════════════════════════════════════
////    //  HELPERS
////    // ══════════════════════════════════════════════════════════════════════════
////
////    private void resetFrameGate() {
////        consecutiveCount = 0;
////        lastLabel        = -1;
////    }
////
////    public String getNameByFaceId(int faceId) {
////        try {
////            User u = userService.getUserByFaceId(faceId);
////            return u != null ? u.getName() : "User #" + faceId;
////        } catch (Exception e) {
////            return "User #" + faceId;
////        }
////    }
////
////    /**
////     * Converts a UserProfile DTO → UserDetails for MainFrame's show* methods
////     * which still accept (User, UserDetails) signatures.
////     */
////    public UserDetails toDetails(UserProfile p) {
////        if (p == null) return new UserDetails();
////        UserDetails d = new UserDetails();
////        d.setId(p.getId());
////        d.setEmployeeId(p.getEmployeeId());
////        d.setDepartment(p.getDepartment());
////        d.setQualification(p.getQualification());
////        d.setAddress(p.getAddress());
////        d.setDateOfBirth(p.getDateOfBirth());
////        d.setNotes(p.getNotes());
////        d.setRollNumber(p.getRollNumber());
////        d.setYear(p.getYear());
////        d.setSection(p.getSection());
////        d.setFatherName(p.getFatherName());
////        d.setSpecialization(p.getSpecialization());
////        d.setJoiningDate(p.getJoiningDate());
////        return d;
////    }
////
////    // ══════════════════════════════════════════════════════════════════════════
////    //  ACCESSORS
////    // ══════════════════════════════════════════════════════════════════════════
////
////    public FaceRecognitionService getFaceService()       { return faceService; }
////    public UserService            getUserService()       { return userService; }
////    public AttendanceService      getAttendanceService() { return attendanceService; }
////    public MainFrame              getMainFrame()         { return mainFrame; }
////    public boolean                isModelTrained()       { return faceService.isModelTrained(); }
////}
//
//package com.college.frs.controller;
//
///*
// * AppController — v7.1 + InsightFace Integration Patch
// * ─────────────────────────────────────────────────────────────────────────────
// * WHAT CHANGED vs pure v7.1:
// *
// *   1. InsightFaceClient injected alongside FaceRecognitionService.
// *   2. processFrame() now routes to Python microservice for recognition.
// *   3. Stability gate logic is IDENTICAL — only the recognizer changed.
// *   4. PIN dialog, lockout, dashboard routing, camera lifecycle: UNTOUCHED.
// *   5. Fallback to legacy SFace when Python service is unavailable.
// *
// * Everything else is copied verbatim from v7.1.
// * Lines marked "// ★ CHANGED" or "// ★ NEW" are the integration points.
// */
//
//import com.college.frs.model.User;
//import com.college.frs.model.UserDetails;
//import com.college.frs.model.UserProfile;
//import com.college.frs.service.AttendanceService;
//import com.college.frs.service.FaceRecognitionService;
//import com.college.frs.service.InsightFaceClient;                         // ★ NEW
//import com.college.frs.service.InsightFaceClient.RecognitionResult;       // ★ NEW
//import com.college.frs.service.UserService;
//import com.college.frs.dao.UserDAO;
//import com.college.frs.dao.AttendanceDAO;
//import com.college.frs.utils.AppLogger;
//import com.college.frs.view.*;
//import org.opencv.core.Mat;
//import org.opencv.core.Rect;
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//
//import javax.swing.*;
//import java.awt.image.BufferedImage;
//import java.util.List;
//import java.util.concurrent.*;
//
//public class AppController {
//
//    private static final Logger LOG = LoggerFactory.getLogger(AppController.class);
//
//    // ── Frame gate ────────────────────────────────────────────────────────────
//    private static final int REQUIRED_CONSECUTIVE_FRAMES =
//            FaceRecognitionService.REQUIRED_CONSECUTIVE_FRAMES;
//
//    // ★ CHANGED — thresholds now read from InsightFaceClient constants
//    private final double THRESHOLD_STRONG  = InsightFaceClient.THRESHOLD_STRONG;
//    private final double THRESHOLD_UNKNOWN = InsightFaceClient.THRESHOLD_UNKNOWN;
//
//    // ── Stability state ───────────────────────────────────────────────────────
//    private int     stableCount      = 0;
//    private int     lastFaceId       = -1;
//    private double  stableConfidence = 0.0;
//    private boolean loginInProgress  = false;
//
//    // ── Session lock ──────────────────────────────────────────────────────────
//    private static final int MAX_PIN_FAILURES = 3;
//    private static final int LOCKOUT_SECONDS  = 30;
//    private static final int CAMERA_FPS       = 30;
//
//    // ── Dependencies ──────────────────────────────────────────────────────────
//    private final FaceRecognitionService faceService;
//    private final InsightFaceClient      insightFaceClient;   // ★ NEW
//    private final UserService            userService;
//    private final AttendanceService      attendanceService;
//    private final MainFrame              mainFrame;
//
//    // ── Camera executor ───────────────────────────────────────────────────────
//    private ScheduledExecutorService cameraExecutor;
//
//    // ── Session-lock state ────────────────────────────────────────────────────
//    private volatile int  pinFailureCount = 0;
//    private volatile long lockoutUntil    = 0L;
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  CONSTRUCTOR
//    // ══════════════════════════════════════════════════════════════════════════
//
//    public AppController(FaceRecognitionService faceService, MainFrame mainFrame) {
//        this.faceService        = faceService;
//        this.insightFaceClient  = new InsightFaceClient();               // ★ NEW
//        this.userService        = new UserService(new UserDAO(), new AttendanceDAO());
//        this.attendanceService  = new AttendanceService();
//        this.mainFrame          = mainFrame;
//    }
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  CAMERA LOOP  (unchanged from v7.1)
//    // ══════════════════════════════════════════════════════════════════════════
//
//    public void startCamera() {
//        stopCamera();
//        if (!faceService.openCamera()) {
//            LOG.error("startCamera: failed to open camera.");
//            return;
//        }
//        cameraExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
//            Thread t = new Thread(r, "camera-loop");
//            t.setDaemon(true);
//            return t;
//        });
//        cameraExecutor.scheduleAtFixedRate(
//                this::processFrame, 0, 1_000 / CAMERA_FPS, TimeUnit.MILLISECONDS);
//        LOG.info("Camera loop started at {} fps.", CAMERA_FPS);
//    }
//
//    public void stopCamera() {
//        if (cameraExecutor != null && !cameraExecutor.isShutdown())
//            cameraExecutor.shutdownNow();
//        cameraExecutor = null;
//        faceService.closeCamera();
//        resetFrameGate();
//        LOG.info("Camera loop stopped.");
//    }
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  FRAME PROCESSING  — ★ CORE CHANGE: recognition delegated to Python
//    // ══════════════════════════════════════════════════════════════════════════
//
//    private void processFrame() {
//        Mat frame = faceService.grabFrame();
//        if (frame == null) return;
//
//        try {
//            // ── Lockout overlay (unchanged) ───────────────────────────────────
//            if (loginInProgress) {
//                updateLoginPanelFrame(frame);
//                return;
//            }
//            if (System.currentTimeMillis() < lockoutUntil) {
//                long remaining = (lockoutUntil - System.currentTimeMillis()) / 1000 + 1;
//                updateLoginPanelFrameLocked(frame, remaining);
//                return;
//            }
//
//            // ── Quick face presence check via Haar (keeps Java doing detection)
//            List<Rect> faces = faceService.detectFaces(frame);
//            if (faces.isEmpty()) {
//                stableCount = 0;
//                updateLoginPanelFrame(frame);
//                return;
//            }
//
//            // ── ★ CHANGED: Send frame to Python for InsightFace recognition ──
//            //    Previously: faceService.recognizeAll(frame, faces)
//            //    Now:        insightFaceClient.recognize(bufferedFrame)
////            BufferedImage buffered = FaceRecognitionService.matToBufferedImage(frame);
////            RecognitionResult result = recognizeWithFallback(buffered);  // ★ NEW helper
//            BufferedImage buffered = FaceRecognitionService.matToBufferedImage(frame);
//
//// 🚨 CRITICAL CHECK
//            if (buffered == null) {
//                return; // skip this frame completely
//            }
//
//            RecognitionResult result = recognizeWithFallback(buffered);
//            // ── Stability gate (identical logic to v7.1) ──────────────────────
//            if (result.isRecognized()) {
//                int    faceId     = result.getLabel();
//                double confidence = result.getConfidence();
//
//                if (confidence < THRESHOLD_UNKNOWN) {
//                    stableCount = 0;
//                    updateLoginPanelFrame(frame);
//                    return;
//                }
//
//                if (faceId == lastFaceId) {
//                    stableCount++;
//                    stableConfidence = (stableConfidence + confidence) / 2.0;
//                } else {
//                    stableCount      = 1;
//                    stableConfidence = confidence;
//                }
//                lastFaceId = faceId;
//
//                if (stableCount >= 3 && !loginInProgress) {
//                    loginInProgress = true;
//                    double finalConf = stableConfidence;
//                    stopCamera();
//
//                    SwingUtilities.invokeLater(() -> {
//                        if (finalConf >= THRESHOLD_STRONG) {
//                            doLogin(faceId, finalConf);
//                        } else {
//                            showPinDialog(result);
//                        }
//                    });
//                    stableCount = 0;
//                }
//            } else {
//                stableCount = 0;
//            }
//
//            updateLoginPanelFrame(frame);
//
//        } finally {
//            frame.release();
//        }
//    }
//
//    /**
//     * ★ NEW — Try InsightFace first; fall back to legacy SFace if the Python
//     *          service is down.  This means the system degrades gracefully
//     *          rather than breaking when the microservice is not running.
//     */
//    private RecognitionResult recognizeWithFallback(BufferedImage buffered) {
//        // Fast path — try InsightFace microservice
//        RecognitionResult result = insightFaceClient.recognize(buffered);
//
//        if (!result.isError()) {
//            return result;
//        }
//
//        // Fallback — legacy SFace via Java (service unavailable or timeout)
//        LOG.warn("InsightFace service unavailable — falling back to SFace.");
//        // We re-detect since we need Rect list for SFace
//        // (In production you may want to show a "Service Offline" banner instead)
//        try {
//            // Reconstruct a Mat from the BufferedImage for legacy recognizeAll
//            // (only needed for fallback path)
//            Mat fallbackMat = bufferedImageToMat(buffered);
//            List<Rect> fallbackFaces = faceService.detectFaces(fallbackMat);
//            if (!fallbackFaces.isEmpty()) {
//                var legacyResults = faceService.recognizeAll(fallbackMat, fallbackFaces);
//                var legacyResult  = legacyResults.get(0);
//                if (legacyResult != null && legacyResult.isRecognized()) {
//                    // Wrap legacy result in InsightFace result shape
//                    return RecognitionResult.recognized(
//                            legacyResult.getLabel(), legacyResult.getConfidence());
//                }
//            }
//            fallbackMat.release();
//        } catch (Exception e) {
//            LOG.error("SFace fallback also failed", e);
//        }
//        return RecognitionResult.noFace();
//    }
//
//    // ── Convert BufferedImage back to Mat (fallback path only) ────────────────
//    private Mat bufferedImageToMat(BufferedImage image) {
//        // Minimal RGB→BGR conversion without OpenCV imread
//        int w = image.getWidth(), h = image.getHeight();
//        byte[] pixels = new byte[w * h * 3];
//        int[] rgb = image.getRGB(0, 0, w, h, null, 0, w);
//        for (int i = 0; i < rgb.length; i++) {
//            pixels[i * 3]     = (byte)( rgb[i]        & 0xFF);  // B
//            pixels[i * 3 + 1] = (byte)((rgb[i] >>  8) & 0xFF);  // G
//            pixels[i * 3 + 2] = (byte)((rgb[i] >> 16) & 0xFF);  // R
//        }
//        Mat mat = new Mat(h, w, org.opencv.core.CvType.CV_8UC3);
//        mat.put(0, 0, pixels);
//        return mat;
//    }
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  PIN DIALOG  (unchanged from v7.1 — only type reference updated)
//    // ══════════════════════════════════════════════════════════════════════════
//
//    private void showPinDialog(RecognitionResult result) {  // ★ type is now InsightFaceClient.RecognitionResult
//        String name = getNameByFaceId(result.getLabel());
//        PinDialog dlg = new PinDialog(mainFrame, name, result.getConfidencePct());
//
//        dlg.addWindowListener(new java.awt.event.WindowAdapter() {
//            @Override public void windowClosed(java.awt.event.WindowEvent e)  { resetAndRestart(); }
//            @Override public void windowClosing(java.awt.event.WindowEvent e) { resetAndRestart(); }
//            private void resetAndRestart() {
//                loginInProgress  = false;
//                stableCount      = 0;
//                lastFaceId       = -1;
//                stableConfidence = 0.0;
//                startCamera();
//            }
//        });
//
//        dlg.setOnPinConfirmed(pin -> {
//            User user = userService.getUserByFaceId(result.getLabel());
//            boolean correct = user != null
//                    && user.getPin() != null
//                    && user.getPin().equals(pin);
//
//            if (correct) {
//                pinFailureCount = 0;
//                lockoutUntil    = 0L;
//                dlg.dispose();
//                doLogin(result.getLabel(), result.getConfidence());
//            } else {
//                pinFailureCount++;
//                LOG.warn("Wrong PIN for faceId={}. Failure {}/{}.",
//                        result.getLabel(), pinFailureCount, MAX_PIN_FAILURES);
//
//                if (pinFailureCount >= MAX_PIN_FAILURES) {
//                    lockoutUntil    = System.currentTimeMillis() + LOCKOUT_SECONDS * 1000L;
//                    pinFailureCount = 0;
//                    loginInProgress = false;
//                    dlg.dispose();
//                    JOptionPane.showMessageDialog(mainFrame,
//                            "Too many wrong PIN attempts.\nAccess locked for "
//                                    + LOCKOUT_SECONDS + " seconds.",
//                            "Access Locked", JOptionPane.WARNING_MESSAGE);
//                } else {
//                    dlg.showError("Wrong PIN. " + (MAX_PIN_FAILURES - pinFailureCount)
//                            + " attempt(s) remaining.");
//                }
//            }
//        });
//
//        dlg.setOnCancelled(() -> {
//            loginInProgress  = false;
//            stableCount      = 0;
//            lastFaceId       = -1;
//            stableConfidence = 0.0;
//            startCamera();
//        });
//
//        dlg.setVisible(true);
//    }
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  CORE LOGIN FLOW  (unchanged from v7.1)
//    // ══════════════════════════════════════════════════════════════════════════
//
//    private void doLogin(int faceId, double confidence) {
//        try {
//            User user = userService.getUserByFaceId(faceId);
//            if (user == null) {
//                LOG.error("doLogin: no user for faceId={}", faceId);
//                loginInProgress = false;
//                return;
//            }
//            attendanceService.markAttendance(user.getId(), confidence);
//            UserProfile profile = userService.getProfileById(user.getId()).orElse(null);
//            stopCamera();
//            routeToDashboard(user, profile);
//        } catch (Exception e) {
//            AppLogger.logError("doLogin failed for faceId=" + faceId, e);
//            loginInProgress = false;
//        }
//    }
//
//    private void routeToDashboard(User user, UserProfile profile) {
//        UserDetails details = profile != null ? toDetails(profile) : new UserDetails();
//        String role = user.getRole() != null ? user.getRole() : "Student";
//        SwingUtilities.invokeLater(() -> {
//            switch (role) {
//                case "Admin"   -> mainFrame.showAdminDashboard(user, details);
//                case "HOD"     -> mainFrame.showHODDashboard(user, details);
//                case "Faculty" -> mainFrame.showFacultyDashboard(user, details);
//                default        -> mainFrame.showUserDashboard(user, details, null);
//            }
//            loginInProgress = false;
//        });
//    }
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  BOOTSTRAP / LOGOUT  (unchanged from v7.1)
//    // ══════════════════════════════════════════════════════════════════════════
//
//    public void loginAs(User user) {
//        LOG.warn("BOOTSTRAP LOGIN as '{}' ({})", user.getName(), user.getRole());
//        loginInProgress = true;
//        stopCamera();
//        UserProfile profile = userService.getProfileById(user.getId()).orElse(null);
//        UserDetails details = profile != null ? toDetails(profile) : new UserDetails();
//        SwingUtilities.invokeLater(() -> {
//            String role = user.getRole() != null ? user.getRole() : "Student";
//            switch (role) {
//                case "Admin"   -> mainFrame.showAdminDashboard(user, details);
//                case "HOD"     -> mainFrame.showHODDashboard(user, details);
//                case "Faculty" -> mainFrame.showFacultyDashboard(user, details);
//                default        -> mainFrame.showUserDashboard(user, details, null);
//            }
//            loginInProgress = false;
//        });
//    }
//
//    public void logout() {
//        pinFailureCount = 0;
//        lockoutUntil    = 0L;
//        loginInProgress = false;
//        SwingUtilities.invokeLater(() -> mainFrame.showLoginPanel());
//        startCamera();
//        LOG.info("User logged out.");
//    }
//
//    public void shutdown() { stopCamera(); }
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  UI HELPERS  (unchanged from v7.1)
//    // ══════════════════════════════════════════════════════════════════════════
//
//    private void updateLoginPanelFrame(Mat frame) {
//        BufferedImage img = FaceRecognitionService.matToBufferedImage(frame);
//        if (img != null)
//            SwingUtilities.invokeLater(() -> mainFrame.getLoginPanel().updateFrame(img));
//    }
//
//    private void updateLoginPanelFrameLocked(Mat frame, long secondsRemaining) {
//        Mat display = frame.clone();
//        org.opencv.imgproc.Imgproc.putText(display,
//                "ACCESS LOCKED — " + secondsRemaining + "s",
//                new org.opencv.core.Point(20, 40),
//                org.opencv.imgproc.Imgproc.FONT_HERSHEY_SIMPLEX,
//                0.9,
//                new org.opencv.core.Scalar(50, 50, 220),
//                2);
//        BufferedImage img = FaceRecognitionService.matToBufferedImage(display);
//        display.release();
//        if (img != null)
//            SwingUtilities.invokeLater(() -> mainFrame.getLoginPanel().updateFrame(img));
//    }
//
//    private void resetFrameGate() { stableCount = 0; lastFaceId = -1; }
//
//    public String getNameByFaceId(int faceId) {
//        try {
//            User u = userService.getUserByFaceId(faceId);
//            return u != null ? u.getName() : "User #" + faceId;
//        } catch (Exception e) { return "User #" + faceId; }
//    }
//
//    public UserDetails toDetails(UserProfile p) {
//        if (p == null) return new UserDetails();
//        UserDetails d = new UserDetails();
//        d.setId(p.getId());
//        d.setEmployeeId(p.getEmployeeId());
//        d.setDepartment(p.getDepartment());
//        d.setQualification(p.getQualification());
//        d.setAddress(p.getAddress());
//        d.setDateOfBirth(p.getDateOfBirth());
//        d.setNotes(p.getNotes());
//        d.setRollNumber(p.getRollNumber());
//        d.setYear(p.getYear());
//        d.setSection(p.getSection());
//        d.setFatherName(p.getFatherName());
//        d.setSpecialization(p.getSpecialization());
//        d.setJoiningDate(p.getJoiningDate());
//        return d;
//    }
//
//    // ══════════════════════════════════════════════════════════════════════════
//    //  ACCESSORS  (unchanged)
//    // ══════════════════════════════════════════════════════════════════════════
//
//    public FaceRecognitionService getFaceService()       { return faceService; }
//    public InsightFaceClient      getInsightFaceClient() { return insightFaceClient; }  // ★ NEW
//    public UserService            getUserService()       { return userService; }
//    public AttendanceService      getAttendanceService() { return attendanceService; }
//    public MainFrame              getMainFrame()         { return mainFrame; }
//    public boolean                isModelTrained()       { return faceService.isModelTrained()
//            || insightFaceClient.isServiceAvailable(); }  // ★ CHANGED
//}

package com.college.frs.controller;

/*
 * AppController — v8.1 (Migration Fix)
 * ─────────────────────────────────────────────────────────────────────────────
 * Fixes over v8.0:
 *
 *  FIX-1  processFrame() guards against a null BufferedImage before calling
 *         InsightFaceClient.recognize().  matToBufferedImage() can return null
 *         on certain OpenCV Mat states (e.g. partially initialised frames at
 *         camera open); sending null to the client caused a NullPointerException
 *         or an empty-byte JPEG that triggered 422 errors on the Python side.
 *
 *  FIX-2  recognizeWithFallback() now only logs at WARN once per unavailability
 *         event, not once per frame, to reduce log noise during the fallback
 *         window.
 *
 * Everything else is identical to v8.0 (AppController_InsightFace.java).
 * PIN logic, lockout, dashboard routing, camera lifecycle: UNTOUCHED.
 */

import com.college.frs.model.User;
import com.college.frs.model.UserDetails;
import com.college.frs.model.UserProfile;
import com.college.frs.service.AttendanceService;
import com.college.frs.service.FaceRecognitionService;
import com.college.frs.service.InsightFaceClient;
import com.college.frs.service.InsightFaceClient.RecognitionResult;
import com.college.frs.service.UserService;
import com.college.frs.dao.UserDAO;
import com.college.frs.dao.AttendanceDAO;
import com.college.frs.utils.AppLogger;
import com.college.frs.view.*;
import org.opencv.core.Mat;
import org.opencv.core.Rect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.*;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.*;

public class AppController {

    private static final Logger LOG = LoggerFactory.getLogger(AppController.class);

    // ── Frame gate ────────────────────────────────────────────────────────────
    private static final int REQUIRED_CONSECUTIVE_FRAMES =
            FaceRecognitionService.REQUIRED_CONSECUTIVE_FRAMES;

    // ── Thresholds from InsightFaceClient ─────────────────────────────────────
    private final double THRESHOLD_STRONG = InsightFaceClient.THRESHOLD_STRONG;
    private final double THRESHOLD_UNKNOWN = InsightFaceClient.THRESHOLD_UNKNOWN;
    private volatile boolean isUserAuthenticated = false;
    // ── Stability state ───────────────────────────────────────────────────────
    private int stableCount = 0;
    private int lastFaceId = -1;
    private volatile boolean loginInProgress = false;
    private volatile RecognitionResult lastResult = RecognitionResult.noFace();
    private long lastRecognitionTime = 0;
    // ── Session lock ──────────────────────────────────────────────────────────
    private static final int MAX_PIN_FAILURES = 3;
    private static final int LOCKOUT_SECONDS = 30;
    private static final int CAMERA_FPS = 15;

    // ── Dependencies ──────────────────────────────────────────────────────────
    private final FaceRecognitionService faceService;
    private final InsightFaceClient insightFaceClient;
    private final UserService userService;
    private final AttendanceService attendanceService;
    private final MainFrame mainFrame;

    // ── Camera executor ───────────────────────────────────────────────────────
    private ScheduledExecutorService cameraExecutor;

    // ── Session-lock state ────────────────────────────────────────────────────
    private volatile int pinFailureCount = 0;
    private volatile long lockoutUntil = 0L;

    // FIX-2: Track fallback state to avoid per-frame log spam
    private volatile boolean lastFrameWasFallback = false;

    // ══════════════════════════════════════════════════════════════════════════
    //  CONSTRUCTOR
    // ══════════════════════════════════════════════════════════════════════════

    public AppController(FaceRecognitionService faceService, MainFrame mainFrame) {
        this.faceService = faceService;
        this.insightFaceClient = new InsightFaceClient();
        this.userService = new UserService(new UserDAO(), new AttendanceDAO());
        this.attendanceService = new AttendanceService();
        this.mainFrame = mainFrame;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  CAMERA LOOP  (unchanged)
    // ══════════════════════════════════════════════════════════════════════════

    public void startCamera() {
        stopCamera();
        if (!faceService.openCamera()) {
            LOG.error("startCamera: failed to open camera.");
            return;
        }
        cameraExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "camera-loop");
            t.setDaemon(true);
            return t;
        });
        cameraExecutor.scheduleAtFixedRate(
                this::processFrame, 0, 1_000 / CAMERA_FPS, TimeUnit.MILLISECONDS);
        LOG.info("Camera loop started at {} fps.", CAMERA_FPS);
    }

    public void stopCamera() {
        if (cameraExecutor != null && !cameraExecutor.isShutdown())
            cameraExecutor.shutdownNow();
        cameraExecutor = null;
        faceService.closeCamera();
        resetFrameGate();
        LOG.info("Camera loop stopped.");
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  FRAME PROCESSING
    // ══════════════════════════════════════════════════════════════════════════

    private void processFrame() {
        if (isUserAuthenticated) {
            return; // 🔥 HARD STOP — nothing runs after login
        }
        Mat frame = faceService.grabFrame();
        if (frame == null) return;

        try {
            // ── Overlays while login/lockout is in progress ───────────────────
            if (loginInProgress) {
                List<Rect> faces = faceService.detectFaces(frame);
                updateLoginPanelFrame(frame,faces);
                return;
            }
            if (System.currentTimeMillis() < lockoutUntil) {
                long rem = (lockoutUntil - System.currentTimeMillis()) / 1000 + 1;
                updateLoginPanelFrameLocked(frame, rem);
                return;
            }

            // ── Haar face presence check (fast, stays in Java) ────────────────
            List<Rect> faces = faceService.detectFaces(frame);
            if (faces.isEmpty()) {
                stableCount = 0;
                updateLoginPanelFrame(frame, faces); // ✅ empty list is fine
                return;
            }

            // ── FIX-1: Convert Mat → BufferedImage with null guard ─────────────
            BufferedImage buffered = FaceRecognitionService.matToBufferedImage(frame);
            if (buffered == null) {
                // matToBufferedImage failed (e.g. empty Mat during camera warmup)
                LOG.debug("processFrame: matToBufferedImage returned null — skipping frame");
                updateLoginPanelFrame(frame,faces);
                return;
            }

            // ── Send to InsightFace (with SFace fallback) ─────────────────────
//            RecognitionResult result = recognizeWithFallback(buffered);
            long now = System.currentTimeMillis();

// 🔥 call API only every 300ms
            if (now - lastRecognitionTime > 500) {

                lastRecognitionTime = now;

                BufferedImage copy = new BufferedImage(
                        buffered.getWidth(),
                        buffered.getHeight(),
                        buffered.getType()
                );

                copy.getGraphics().drawImage(buffered, 0, 0, null);

                CompletableFuture.runAsync(() -> {

                    if (isUserAuthenticated) return; // 🔥 stop background task

                    RecognitionResult res = recognizeWithFallback(copy);

                    if (res != null && !isUserAuthenticated) {
                        lastResult = res;
                    }
                });
            }

            RecognitionResult result = lastResult;

            // ── Stability gate ────────────────────────────────────────────────
            String status = result.getStatus();

            if ("strong".equals(status) || "weak".equals(status)) {

                int faceId = result.getLabel();
                double confidence = result.getConfidence();

                if (confidence < THRESHOLD_UNKNOWN) {
                    stableCount = 0;
                    lastFaceId = -1;
                    updateLoginPanelFrame(frame, faces);
                    return;
                }

                if (faceId == lastFaceId) {
                    stableCount++;
                } else {
                    stableCount = 1;
                }
                lastFaceId = faceId;

                if (stableCount >= 3 && !loginInProgress && !isUserAuthenticated) {

                    LOG.error("🔥 STATUS: {}", status);
                    LOG.error("🔥 CONF: {}", confidence);

                    loginInProgress = true;

                    SwingUtilities.invokeLater(() -> {

                        if ("strong".equals(status)) {

                            stopCamera();
                            doLogin(faceId, confidence);

                        } else if ("weak".equals(status)) {

                            stopCamera();
                            showPinDialog(result.getLabel(), result.getConfidence());

                        } else {

                            loginInProgress = false;
                            stableCount = 0;
                            lastFaceId = -1;
                        }
                    });

                    stableCount = 0;
                }

            } else {
                stableCount = 0;
            }

            updateLoginPanelFrame(frame, faces);

        } finally {
            frame.release();
        }
    }


//    /**
//     * FIX-2: Try InsightFace; fall back to SFace only when service is down.
//     * Logs the fallback switch once, not on every frame.
//     */
//    private RecognitionResult recognizeWithFallback(BufferedImage buffered) {
//        RecognitionResult result = insightFaceClient.recognize(buffered);
//
//        if (!result.isError()) {
//            if (lastFrameWasFallback) {
//                LOG.info("recognizeWithFallback: InsightFace service restored.");
//                lastFrameWasFallback = false;
//            }
//            return result;
//        }
//
//        // Service unavailable or timed out — fall back to SFace
//        if (!lastFrameWasFallback) {
//            LOG.warn("recognizeWithFallback: InsightFace unavailable — switching to SFace fallback.");
//            lastFrameWasFallback = true;
//        }
//
//        try {
//            Mat fallbackMat = bufferedImageToMat(buffered);
//            List<Rect> fallbackFaces = faceService.detectFaces(fallbackMat);
//            if (!fallbackFaces.isEmpty()) {
//                var legacyResults = faceService.recognizeAll(fallbackMat, fallbackFaces);
//                var legacyResult  = legacyResults.get(0);
//                if (legacyResult != null && legacyResult.isRecognized()) {
//                    fallbackMat.release();
//                    return RecognitionResult.recognized(
//                            legacyResult.getLabel(), legacyResult.getConfidence());
//                }
//            }
//            fallbackMat.release();
//        } catch (Exception e) {
//            LOG.error("SFace fallback also failed", e);
//        }
//        return RecognitionResult.noFace();
//    }
private RecognitionResult recognizeWithFallback(BufferedImage buffered) {
    RecognitionResult result = insightFaceClient.recognize(buffered);

    if (result == null || result.isError()) {
        LOG.warn("InsightFace recognition failed — no fallback will be used.");
        return RecognitionResult.noFace();
    }

    return result;
}

    /** BufferedImage → BGR Mat (fallback path only). */
    private Mat bufferedImageToMat(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        byte[] pixels = new byte[w * h * 3];
        int[]  rgb    = image.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < rgb.length; i++) {
            pixels[i * 3]     = (byte)( rgb[i]        & 0xFF);  // B
            pixels[i * 3 + 1] = (byte)((rgb[i] >>  8) & 0xFF);  // G
            pixels[i * 3 + 2] = (byte)((rgb[i] >> 16) & 0xFF);  // R
        }
        Mat mat = new Mat(h, w, org.opencv.core.CvType.CV_8UC3);
        mat.put(0, 0, pixels);
        return mat;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  PIN DIALOG  (unchanged — only type reference is InsightFaceClient.RecognitionResult)
    // ══════════════════════════════════════════════════════════════════════════

    private void showPinDialog(int faceId, double confidence) {

        String name = getNameByFaceId(faceId);
        PinDialog dlg = new PinDialog(mainFrame, name, (int)(confidence * 100));

        dlg.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e)  { cancelAndRestart(); }
            @Override public void windowClosing(java.awt.event.WindowEvent e) { cancelAndRestart(); }

            private void cancelAndRestart() {
                loginInProgress = false;
                stableCount = 0;
                lastFaceId = -1;
                if (!isUserAuthenticated) {
                    startCamera();
                }
            }
        });

        dlg.setOnPinConfirmed(pin -> {
            User user = userService.getUserByFaceId(faceId);

            boolean correct = user != null
                    && user.getPin() != null
                    && user.getPin().equals(pin);

            if (correct) {
                pinFailureCount = 0;
                lockoutUntil = 0L;
                isUserAuthenticated = true;
                dlg.dispose();
                doLogin(faceId, confidence);
            } else {
                pinFailureCount++;

                if (pinFailureCount >= MAX_PIN_FAILURES) {
                    lockoutUntil = System.currentTimeMillis() + LOCKOUT_SECONDS * 1000L;
                    pinFailureCount = 0;
                    loginInProgress = false;
                    dlg.dispose();

                    JOptionPane.showMessageDialog(mainFrame,
                            "Too many wrong PIN attempts.\nAccess locked for "
                                    + LOCKOUT_SECONDS + " seconds.",
                            "Access Locked", JOptionPane.WARNING_MESSAGE);
                } else {
                    dlg.showError("Wrong PIN. "
                            + (MAX_PIN_FAILURES - pinFailureCount)
                            + " attempt(s) remaining.");
                }
            }
        });

        dlg.setOnCancelled(() -> {
            loginInProgress = false;
            stableCount = 0;
            lastFaceId = -1;
            if (!isUserAuthenticated) {
                startCamera();
            }
        });

        dlg.setVisible(true);
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  CORE LOGIN FLOW  (unchanged)
    // ══════════════════════════════════════════════════════════════════════════
    private void doLogin(int faceId, double confidence) {

        // 🔥 STEP 4 FIX — ADD THESE LINES
        isUserAuthenticated = true;                 // HARD LOCK SYSTEM
        lastResult = RecognitionResult.noFace();    // CLEAR OLD RESULT

        try {
            User user = userService.getUserByFaceId(faceId);
            if (user == null) {
                LOG.error("doLogin: no user for faceId={}", faceId);
                loginInProgress = false;
                return;
            }

            attendanceService.markAttendance(user.getId(), confidence);

            UserProfile profile = userService.getProfileById(user.getId()).orElse(null);

            stopCamera();  // already correct 👍

            routeToDashboard(user, profile);

        } catch (Exception e) {
            AppLogger.logError("doLogin failed for faceId=" + faceId, e);
            loginInProgress = false;
        }
    }

    private void routeToDashboard(User user, UserProfile profile) {
        UserDetails details = profile != null ? toDetails(profile) : new UserDetails();
        String role = user.getRole() != null ? user.getRole() : "Student";
        SwingUtilities.invokeLater(() -> {
            switch (role) {
                case "Admin"   -> mainFrame.showAdminDashboard(user, details);
                case "HOD"     -> mainFrame.showHODDashboard(user, details);
                case "Faculty" -> mainFrame.showFacultyDashboard(user, details);
                default        -> mainFrame.showUserDashboard(user, details, null);
            }
            loginInProgress = false;
        });
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  BOOTSTRAP / LOGOUT  (unchanged)
    // ══════════════════════════════════════════════════════════════════════════

    public void loginAs(User user) {
        LOG.warn("BOOTSTRAP LOGIN as '{}' ({})", user.getName(), user.getRole());
        loginInProgress = true;
        stopCamera();
        UserProfile profile = userService.getProfileById(user.getId()).orElse(null);
        UserDetails details = profile != null ? toDetails(profile) : new UserDetails();
        SwingUtilities.invokeLater(() -> {
            String role = user.getRole() != null ? user.getRole() : "Student";
            switch (role) {
                case "Admin"   -> mainFrame.showAdminDashboard(user, details);
                case "HOD"     -> mainFrame.showHODDashboard(user, details);
                case "Faculty" -> mainFrame.showFacultyDashboard(user, details);
                default        -> mainFrame.showUserDashboard(user, details, null);
            }
            loginInProgress = false;
        });
    }

    public void logout() {
        isUserAuthenticated = false;
        pinFailureCount = 0;
        lockoutUntil    = 0L;
        loginInProgress = false;
        SwingUtilities.invokeLater(() -> mainFrame.showLoginPanel());
        startCamera();
        LOG.info("User logged out.");
    }

    public void shutdown() { stopCamera(); }

    // ══════════════════════════════════════════════════════════════════════════
    //  UI HELPERS  (unchanged)
    // ══════════════════════════════════════════════════════════════════════════

//    private void updateLoginPanelFrame(Mat frame) {
//        BufferedImage img = FaceRecognitionService.matToBufferedImage(frame);
//        if (img != null)
//            SwingUtilities.invokeLater(() -> mainFrame.getLoginPanel().updateFrame(img));
//    }
private void updateLoginPanelFrame(Mat frame, List<Rect> faces) {

    RecognitionResult result = lastResult;
    if (result == null) return;

    String status = result.getStatus();
    int faceId = result.getLabel();
    double confidence = result.getConfidence();

    String name = "Unknown";

    if (faceId != -1 && !"unknown".equals(status)) {
        name = getNameByFaceId(faceId);
    }

    org.opencv.core.Scalar color;

    if ("strong".equals(status)) {
        color = new org.opencv.core.Scalar(0, 255, 0);

    } else if ("weak".equals(status)) {
        color = new org.opencv.core.Scalar(0, 165, 255);

    } else {
        color = new org.opencv.core.Scalar(0, 0, 255);
        name = "Unknown";
    }

    for (Rect r : faces) {

        org.opencv.imgproc.Imgproc.rectangle(frame, r, color, 2);

        String text = name + " (" + String.format("%.2f%%", confidence * 100) + ")";

        org.opencv.imgproc.Imgproc.putText(
                frame,
                text,
                new org.opencv.core.Point(r.x, r.y - 10),
                org.opencv.imgproc.Imgproc.FONT_HERSHEY_SIMPLEX,
                0.6,
                color,
                2
        );
    }

    // ✅ 🔥 MOST IMPORTANT FIX
    BufferedImage img = FaceRecognitionService.matToBufferedImage(frame);

    if (img != null) {
        SwingUtilities.invokeLater(() ->
                mainFrame.getLoginPanel().updateFrame(img)
        );
    }
}

    private void updateLoginPanelFrameLocked(Mat frame, long secondsRemaining) {
        Mat display = frame.clone();
        org.opencv.imgproc.Imgproc.putText(display,
                "ACCESS LOCKED — " + secondsRemaining + "s",
                new org.opencv.core.Point(20, 40),
                org.opencv.imgproc.Imgproc.FONT_HERSHEY_SIMPLEX,
                0.9,
                new org.opencv.core.Scalar(50, 50, 220),
                2);
        BufferedImage img = FaceRecognitionService.matToBufferedImage(display);
        display.release();
        if (img != null)
            SwingUtilities.invokeLater(() -> mainFrame.getLoginPanel().updateFrame(img));
    }

    private void resetFrameGate() { stableCount = 0; lastFaceId = -1; }

    public String getNameByFaceId(int faceId) {
        try {
            User u = userService.getUserByFaceId(faceId);
            return u != null ? u.getName() : "User #" + faceId;
        } catch (Exception e) { return "User #" + faceId; }
    }

    public UserDetails toDetails(UserProfile p) {
        if (p == null) return new UserDetails();
        UserDetails d = new UserDetails();
        d.setId(p.getId());
        d.setEmployeeId(p.getEmployeeId());
        d.setDepartment(p.getDepartment());
        d.setQualification(p.getQualification());
        d.setAddress(p.getAddress());
        d.setDateOfBirth(p.getDateOfBirth());
        d.setNotes(p.getNotes());
        d.setRollNumber(p.getRollNumber());
        d.setYear(p.getYear());
        d.setSection(p.getSection());
        d.setFatherName(p.getFatherName());
        d.setSpecialization(p.getSpecialization());
        d.setJoiningDate(p.getJoiningDate());
        return d;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  ACCESSORS  (unchanged)
    // ══════════════════════════════════════════════════════════════════════════

    public FaceRecognitionService getFaceService()       { return faceService; }
    public InsightFaceClient      getInsightFaceClient() { return insightFaceClient; }
    public UserService            getUserService()       { return userService; }
    public AttendanceService      getAttendanceService() { return attendanceService; }
    public MainFrame              getMainFrame()         { return mainFrame; }
    public boolean                isModelTrained() {
        return faceService.isModelTrained() || insightFaceClient.isServiceAvailable();
    }
}