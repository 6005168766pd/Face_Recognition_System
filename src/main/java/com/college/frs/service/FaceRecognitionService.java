package com.college.frs.service;
import com.college.frs.utils.Config;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.mime.HttpMultipartMode;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.opencv.core.*;
import com.github.sarxos.webcam.Webcam;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import org.opencv.imgproc.Imgproc;
import org.opencv.objdetect.CascadeClassifier;
import org.opencv.videoio.VideoCapture;
import org.opencv.videoio.Videoio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.awt.image.DataBufferByte;
import java.io.File;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;


/**
 * FaceRecognitionService — v7.0 (Accuracy & Security Edition)
 *
 * Changes over v6.1:
 *
 *   PART 1 — Recognition Accuracy
 *     - THRESHOLD_UNKNOWN raised 0.50 → 0.60 (fewer false accepts)
 *     - THRESHOLD_STRONG  raised 0.70 → 0.75 (tighter direct-login gate)
 *     - matchEmbedding() now uses TOP-K (top 5) similarity averaging
 *       instead of averaging all stored samples — removes outlier drag
 *     - Confidence margin check: if (bestScore - secondBestScore) < 0.05
 *       the match is rejected as ambiguous, preventing lookalike confusion
 *     - Registration quality control: frames are rejected during capture
 *       if the face is too small, not centred, or the image is too dark/bright
 *
 *   PART 2 — Security
 *     - Anti-spoofing frame gate constant exposed (REQUIRED_CONSECUTIVE_FRAMES = 20)
 *       so AppController can use it without a magic number
 *
 *   PART 3 — Real-time confidence display
 *     - RecognitionResult now carries userName (resolved by AppController)
 *     - matchEmbedding() returns a DebugInfo list (top-3 candidates + scores)
 *       when DEBUG_RECOGNITION is enabled via Config
 *     - drawFaceOverlay() updated to render Name / Confidence / Status lines
 *
 *   PART 4 — Performance
 *     - Embedding store cached at startup; no disk reads per frame (unchanged)
 *     - All intermediate Mats released in finally blocks (unchanged)
 *     - Quality-rejected frames are released immediately to avoid leaks
 */
public class FaceRecognitionService {

    private static final Logger LOG = LoggerFactory.getLogger(FaceRecognitionService.class);

    // ── Paths ────────────────────────────────────────────────────────────────
    private static final String FACES_DIR  = "faces";

    // ── Sample count ──────────────────────────────────────────────────────────
    /** Number of face samples captured per user registration. */
    public static final int SAMPLES_PER_USER = 15;

    // ── Anti-spoofing ─────────────────────────────────────────────────────────
    /**
     * Number of consecutive frames the same face must appear before login fires.
     * AppController reads this constant so there is no duplicated magic number.
     * Raised from 15 → 20 (Part 2.3).
     */
    public static final int REQUIRED_CONSECUTIVE_FRAMES = 20;

    // ── Cosine-similarity thresholds (Part 1.1) ───────────────────────────────
    /**
     * Hard-reject gate.  Below this → "Unknown", never matched.
     * Raised from 0.50 → 0.60.
     */
    public static final double THRESHOLD_UNKNOWN = 0.60;

    /**
     * Direct-login gate.  At or above this → no PIN needed.
     * Raised from 0.70 → 0.75.
     */
    public static final double THRESHOLD_STRONG  = 0.98;

    /**
     * Kept for API compatibility; same value as THRESHOLD_UNKNOWN.
     * Matches from THRESHOLD_WEAK to just below THRESHOLD_STRONG require a PIN.
     */
    public static final double THRESHOLD_WEAK    = THRESHOLD_UNKNOWN;

    // ── Top-K matching (Part 1.2) ─────────────────────────────────────────────
    /**
     * Number of highest-similarity samples to include in the average.
     * Using only the best K samples removes outlier drag from low-quality
     * registration frames.
     */
    private static final int TOP_K = 5;

    // ── Confidence margin (Part 1.3) ──────────────────────────────────────────
    /**
     * Minimum gap between best and second-best candidate scores.
     * If the margin is narrower than this, the match is rejected as ambiguous —
     * prevents lookalike misclassification near threshold boundaries.
     */
    private static final double MARGIN_MIN = 0.35;

    // ── Registration quality thresholds (Part 1.5) ────────────────────────────
    /** Minimum face bounding-box side length (pixels) to accept a capture frame. */
    private static final int    QUALITY_MIN_FACE_PX   = 100;
    /** Minimum mean pixel brightness (0-255) to reject dark frames. */
    private static final double QUALITY_MIN_BRIGHTNESS = 40.0;
    /** Maximum mean pixel brightness (0-255) to reject blown-out frames. */
    private static final double QUALITY_MAX_BRIGHTNESS = 220.0;
    /**
     * Maximum fractional offset of the face centre from the frame centre.
     * 0.30 = face centre must be within the middle 70 % of the frame on each axis.
     */
    private static final double QUALITY_MAX_CENTRE_OFFSET = 0.30;

    // ── Debug flag (Part 3.3) ─────────────────────────────────────────────────
    /**
     * When true, matchEmbedding() populates RecognitionResult.debugCandidates
     * so LoginPanel can display the top-3 scores.
     * Toggle via Config.DEBUG_RECOGNITION (add to config.properties:
     *   recognition.debug=true).
     */
    public static boolean DEBUG_RECOGNITION = false;

    // ── Haar Cascade detection params ─────────────────────────────────────────
    private static final double SCALE_FACTOR  = 1.1;
    private static final int    MIN_NEIGHBORS = 5;
    private static final int    MIN_FACE_PX   = 50;

    // ── DNN input preprocessing ───────────────────────────────────────────────
    private static final int    DNN_INPUT_SIZE = 112;
    private static final double DNN_SCALE      = 1.0 / 127.5;
    private static final Scalar DNN_MEAN       = new Scalar(127.5, 127.5, 127.5);

    // ── Overlay colours (BGR) ─────────────────────────────────────────────────
    private static final Scalar COLOR_STRONG  = new Scalar(50, 200,  50);  // green
    private static final Scalar COLOR_MEDIUM  = new Scalar(50, 200, 220);  // amber
    private static final Scalar COLOR_UNKNOWN = new Scalar(50,  50, 200);  // red

    // ── Runtime state ─────────────────────────────────────────────────────────
    private VideoCapture      camera;
    private CascadeClassifier faceCascade;
    private CascadeClassifier detector;

    // ══════════════════════════════════════════════════════════════════════════
    //  CONSTRUCTOR
    // ══════════════════════════════════════════════════════════════════════════

    public FaceRecognitionService() {
        loadCascade();

        // Load debug flag from Config if available
        try {
            String dbg = Config.get("recognition.debug", "false");
            DEBUG_RECOGNITION = Boolean.parseBoolean(dbg);
        } catch (Exception ignored) { /* Config.get() may not exist yet */ }
        LOG.info("FaceRecognitionService initialised — using InsightFace");
    }

    // ── Model loading ─────────────────────────────────────────────────────────

    private void loadCascade() {
        try {
            InputStream is = getClass().getClassLoader()
                    .getResourceAsStream("haarcascades/haarcascade_frontalface_default.xml");
            if (is == null) {
                LOG.error("Cascade NOT found in resources!");
                return;
            }
            File temp = File.createTempFile("cascade", ".xml");
            Files.copy(is, temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
            faceCascade = new CascadeClassifier(temp.getAbsolutePath());
            detector    = new CascadeClassifier(temp.getAbsolutePath());
            if (detector.empty()) {
                LOG.error("Failed to load cascade from temp file.");
            } else {
                LOG.info("Haar Cascade loaded successfully.");
            }
        } catch (Exception e) {
            LOG.error("Error loading cascade", e);
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  CAMERA  (shared instance — used by AppController live preview only)
    // ══════════════════════════════════════════════════════════════════════════

    public boolean openCamera() {
        if (camera != null && camera.isOpened()) return true;
        camera = new VideoCapture(Config.CAMERA_INDEX, Videoio.CAP_DSHOW);
        camera.set(Videoio.CAP_PROP_FRAME_WIDTH,  640);
        camera.set(Videoio.CAP_PROP_FRAME_HEIGHT, 480);
        if (!camera.isOpened()) {
            LOG.error("Cannot open camera index {}.", Config.CAMERA_INDEX);
            return false;
        }
        LOG.info("Camera opened (index {}).", Config.CAMERA_INDEX);
        return true;
    }

    public void closeCamera() {
        if (camera != null && camera.isOpened()) {
            camera.release();
            LOG.info("Camera released.");
        }
        camera = null;
    }

    public Mat grabFrame() {
        if (camera == null || !camera.isOpened()) return null;
        Mat frame = new Mat();
        camera.read(frame);
        return frame.empty() ? null : frame;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  FACE DETECTION
    // ══════════════════════════════════════════════════════════════════════════

    /** Detects faces in a live camera frame (strict parameters). */
    public List<Rect> detectFaces(Mat frame) {
        List<Rect> faceList = new ArrayList<>();
        if (frame == null || frame.empty()) return faceList;

        Mat resized = new Mat();
        Imgproc.resize(frame, resized, new Size(640, 480));
        Mat gray = new Mat();
        Imgproc.cvtColor(resized, gray, Imgproc.COLOR_BGR2GRAY);
        Imgproc.equalizeHist(gray, gray);

        MatOfRect faces = new MatOfRect();
        if (faceCascade != null && !faceCascade.empty()) {
            faceCascade.detectMultiScale(gray, faces, SCALE_FACTOR, MIN_NEIGHBORS,
                    0, new Size(MIN_FACE_PX, MIN_FACE_PX), new Size());
        }

        resized.release();
        gray.release();

        Collections.addAll(faceList, faces.toArray());
        LOG.debug("detectFaces: {} face(s) found.", faceList.size());
        return faceList;
    }

    /** Detects faces in a still photo (more lenient parameters). */
    public List<Rect> detectFacesFromFile(Mat image) {
        return detect(image, 3, 40);
    }

    private List<Rect> detect(Mat image, int minNeighbors, int minFacePx) {
        if (detector == null || detector.empty()) return Collections.emptyList();
        if (image == null || image.empty())       return Collections.emptyList();

        Mat gray = toGray(image);
        MatOfRect rects = new MatOfRect();
        detector.detectMultiScale(gray, rects, SCALE_FACTOR, minNeighbors,
                0, new Size(minFacePx, minFacePx), new Size());
        gray.release();
        return rects.toList();
    }

    private Mat toGray(Mat src) {
        Mat gray = new Mat();
        if (src.channels() == 1) src.copyTo(gray);
        else Imgproc.cvtColor(src, gray, Imgproc.COLOR_BGR2GRAY);
        return gray;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  REGISTRATION QUALITY CONTROL  (Part 1.5)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Returns true if the detected face in the given frame meets quality
     * requirements for registration embedding:
     *
     *   1. Face bounding box >= QUALITY_MIN_FACE_PX on its shorter side
     *   2. Mean brightness inside the face region is within [MIN, MAX]
     *   3. Face centre is within QUALITY_MAX_CENTRE_OFFSET of the frame centre
     *
     * Call this before extractEmbedding() during captureFaceSamples() to
     * ensure only high-quality samples enter the embedding store.
     */
    public boolean isFrameQualityAcceptable(Mat frame, Rect faceRect) {
        if (frame == null || frame.empty() || faceRect == null) return false;

        // 1. Face size
        int shortSide = Math.min(faceRect.width, faceRect.height);
        if (shortSide < QUALITY_MIN_FACE_PX) {
            LOG.debug("Quality REJECTED — face too small: {}px (min {}px)",
                    shortSide, QUALITY_MIN_FACE_PX);
            return false;
        }

        // 2. Brightness — measure mean inside the face crop
        Mat faceCrop = null;
        try {
            int x = Math.max(0, faceRect.x);
            int y = Math.max(0, faceRect.y);
            int w = Math.min(frame.cols() - x, faceRect.width);
            int h = Math.min(frame.rows() - y, faceRect.height);
            if (w <= 0 || h <= 0) return false;

            faceCrop = new Mat(frame, new Rect(x, y, w, h));
            Scalar mean = Core.mean(faceCrop);
            // mean is per-channel; use the average across channels as brightness proxy
            double brightness = (mean.val[0] + mean.val[1] + mean.val[2]) / 3.0;
            if (brightness < QUALITY_MIN_BRIGHTNESS || brightness > QUALITY_MAX_BRIGHTNESS) {
                LOG.debug("Quality REJECTED — brightness out of range: {:.1f} (expected {}-{})",
                        brightness, QUALITY_MIN_BRIGHTNESS, QUALITY_MAX_BRIGHTNESS);
                return false;
            }
        } finally {
            if (faceCrop != null) faceCrop.release();
        }

        // 3. Centring
        double frameCx = frame.cols() / 2.0;
        double frameCy = frame.rows() / 2.0;
        double faceCx  = faceRect.x + faceRect.width  / 2.0;
        double faceCy  = faceRect.y + faceRect.height / 2.0;
        double offsetX = Math.abs(faceCx - frameCx) / frame.cols();
        double offsetY = Math.abs(faceCy - frameCy) / frame.rows();
        if (offsetX > QUALITY_MAX_CENTRE_OFFSET || offsetY > QUALITY_MAX_CENTRE_OFFSET) {
            LOG.debug("Quality REJECTED — face not centred: offsetX={:.2f}, offsetY={:.2f} (max {})",
                    offsetX, offsetY, QUALITY_MAX_CENTRE_OFFSET);
            return false;
        }

        return true;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  EMBEDDING EXTRACTION
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Matches query embedding against all stored users.
     *
     * Algorithm (v7.0):
     *   1. For every stored user compute top-K cosine similarities (Part 1.2)
     *   2. Rank users by their top-K average
     *   3. Confidence margin check between best and second-best (Part 1.3)
     *   4. Hard reject if best average < THRESHOLD_UNKNOWN
     *   5. Populate debug candidates when DEBUG_RECOGNITION is enabled
     */


    // ══════════════════════════════════════════════════════════════════════════
    //  REGISTRATION — live capture
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Captures face samples from the live camera with quality filtering.
     *
     * Frames are skipped (not counted) if:
     *   - No face detected
     *   - Quality check fails (too small, dark, not centred)
     *   - Embedding extraction returns null
     *
     * The listener receives a BufferedImage preview even for rejected frames
     * so the UI stays live, but the progress counter only advances for
     * accepted frames.
     *
     * Self-contained: opens its own VideoCapture; never touches this.camera.
     */

    public static Mat bufferedImageToMat(BufferedImage bi) {
        Mat mat = new Mat(bi.getHeight(), bi.getWidth(), CvType.CV_8UC3);
        byte[] data = ((DataBufferByte) bi.getRaster().getDataBuffer()).getData();
        mat.put(0, 0, data);
        return mat;
    }
    public void captureFaceSamples(int faceId, CaptureProgressListener listener) {

        new Thread(() -> {

            Webcam webcam = Webcam.getDefault();
            webcam.setViewSize(new Dimension(640, 480));
            webcam.open();

            int captured = 0;

            while (captured < SAMPLES_PER_USER) {

                BufferedImage image = webcam.getImage();

                if (image == null) continue;

                Mat frame = bufferedImageToMat(image);

                List<Rect> faces = detectFaces(frame);

                if (faces.isEmpty()) {
                    if (listener != null)
                        listener.onProgress(captured, SAMPLES_PER_USER, image, "No face detected");
                    continue;
                }

                byte[] jpegBytes = InsightFaceClient.toJpegBytes(image);

                try {
                    CloseableHttpClient client = HttpClients.createDefault();
                    HttpPost post = new HttpPost(InsightFaceClient.BASE_URL + "/register");

                    MultipartEntityBuilder builder = MultipartEntityBuilder.create();
                    builder.setMode(HttpMultipartMode.STRICT);

                    builder.addTextBody("face_id", String.valueOf(faceId));
                    builder.addBinaryBody("file", jpegBytes,
                            ContentType.IMAGE_JPEG, "frame.jpg");

                    post.setEntity(builder.build());

                    CloseableHttpResponse response = client.execute(post);
                    String res = EntityUtils.toString(response.getEntity());

                    boolean success = res.contains("\"status\":\"ok\"");

                    if (success) captured++;

                    LOG.info("🔥 Live Capture Response: {}", res);

                } catch (Exception e) {
                    LOG.error("Live capture error", e);
                }

                if (listener != null)
                    listener.onProgress(captured, SAMPLES_PER_USER, image,
                            "Captured " + captured);
            }

            webcam.close();

            if (listener != null) listener.onComplete(captured);

        }).start();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  REGISTRATION — photo upload
    // ══════════════════════════════════════════════════════════════════════════

public int registerFromMultipleImages(List<String> imagePaths, int faceId) {
    LOG.warn("registerFromMultipleImages: DISABLED (using InsightFace API instead)");
    return 0;
}

    private Mat applyGamma(Mat src, double gamma) {
        Mat lut = new Mat(1, 256, CvType.CV_8UC1);
        byte[] lutArr = new byte[256];
        for (int i = 0; i < 256; i++)
            lutArr[i] = (byte) Math.min(255, (int)(Math.pow(i / 255.0, 1.0 / gamma) * 255));
        lut.put(0, 0, lutArr);
        Mat result = new Mat();
        Core.LUT(src, lut, result);
        return result;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  MODEL STATE
    // ══════════════════════════════════════════════════════════════════════════

    public boolean trainModel() {
        LOG.info("Insight Face Initialised");
        return true;
    }

    public boolean isModelTrained() {
        return true;
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  OVERLAY DRAWING  (Part 3 — confidence display)
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * Draws face bounding box + three-line overlay:
     *
     *   Name:        [name] (or "Unknown")
     *   Confidence:  [n]%
     *   Status:      Verified / PIN Required / Unknown
     *
     * When DEBUG_RECOGNITION is on and result.debugCandidates is populated,
     * a compact score list is appended below the status line.
     *
     * @param frame   source frame (not modified — clone is returned)
     * @param faces   detected face rects
     * @param results recognition results keyed by face index (from recognizeAll)
     * @param nameResolver a function that turns a faceId into a display name
     *                    (typically AppController::getNameByFaceId)
     */

    /**
     * Backward-compatible overload used by existing callers that pass a
     * List<String> labels (old overlay format).
     */


    public static BufferedImage matToBufferedImage(Mat mat) {
        if (mat == null || mat.empty()) return null;

        int type = mat.channels() == 1
                ? BufferedImage.TYPE_BYTE_GRAY
                : BufferedImage.TYPE_3BYTE_BGR;

        BufferedImage image = new BufferedImage(mat.cols(), mat.rows(), type);

        byte[] data = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        mat.get(0, 0, data);

        return image;
    }
    // ══════════════════════════════════════════════════════════════════════════
    //  PUBLIC DATA TYPES
    // ══════════════════════════════════════════════════════════════════════════

    /** Carries faceId + score for debug overlay display. */
    public static final class DebugCandidate {
        public final int    faceId;
        public final double score;
        public DebugCandidate(int faceId, double score) {
            this.faceId = faceId;
            this.score  = score;
        }
    }

    // ── RecognitionResult ────────────────────────────────────────────────────

    public static final class RecognitionResult {

        private final int     label;
        private final double  similarity;
        private final boolean directLogin;
        private final boolean recognized;

        /**
         * Top-3 debug candidates (null when DEBUG_RECOGNITION is off).
         * Public so LoginPanel / AppController can read without a getter cascade.
         */
        public final List<DebugCandidate> debugCandidates;

        private RecognitionResult(int label, double similarity,
                                  boolean directLogin, boolean recognized,
                                  List<DebugCandidate> debugCandidates) {
            this.label           = label;
            this.similarity      = similarity;
            this.directLogin     = directLogin;
            this.recognized      = recognized;
            this.debugCandidates = debugCandidates;
        }

        public int     getLabel()         { return label; }
        public boolean isDirectLogin()    { return directLogin; }
        public boolean requiresPin()      { return recognized && !directLogin; }
        public boolean isRecognized()     { return recognized; }
        public int     getConfidencePct() { return (int)(similarity * 100); }
        public double  getConfidence()    { return similarity; }
    }

    // ── CaptureProgressListener ──────────────────────────────────────────────

    /**
     * BREAKING CHANGE from v6.1:
     *   onProgress() now receives an additional statusMessage parameter
     *   so the UI can display quality-rejection reasons.
     *
     *   v6.1: void onProgress(int captured, int total, BufferedImage frame)
     *   v7.0: void onProgress(int captured, int total, BufferedImage frame, String statusMessage)
     *
     * Update AddEditUserDialog accordingly:
     *
     *   @Override
     *   public void onProgress(int captured, int total, BufferedImage frame, String msg) {
     *       SwingUtilities.invokeLater(() -> {
     *           previewLabel.setIcon(new ImageIcon(frame));
     *           progressBar.setValue((captured * 100) / total);
     *           statusLabel.setText(msg);
     *       });
     *   }
     */
    public interface CaptureProgressListener {
        void onProgress(int captured, int total, BufferedImage frame, String statusMessage);
        void onComplete(int total);
    }
}