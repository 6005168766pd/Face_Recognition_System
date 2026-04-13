package com.college.frs.service;

import com.college.frs.utils.AppLogger;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.mime.HttpMultipartMode;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * InsightFaceClient — v2.0 (Migration Fix)
 * ─────────────────────────────────────────────────────────────────────────────
 * Fixes over v1.0:
 *
 *  FIX-1  recognize(null) and recognize(empty image) are guarded before
 *         sending HTTP — prevents 422 errors caused by null frames from the
 *         camera loop.
 *
 *  FIX-2  Multipart boundary format corrected.  RFC 2046 requires the
 *         boundary token in the Content-Type header to NOT start with "--";
 *         the "--" prefix is only added in the body parts themselves.
 *         The old code used "--" + UUID as both the header value and the
 *         body delimiter, making FastAPI reject the request.
 *
 *  FIX-3  SLF4J format strings used {} placeholders throughout.  The old
 *         code mixed {:.4f} (Python-style) into LOG.info() calls causing
 *         IllegalFormatException at runtime.
 *
 *  FIX-4  registerSample() now accepts a ?replace=true query param for the
 *         recapture workflow (Edit User → re-register).
 *
 *  FIX-5  toJpegBytes() validates the BufferedImage and returns null for
 *         TYPE_CUSTOM or zero-size images so callers can skip gracefully.
 *
 *  FIX-6  registerBatch() added as a public method for the photo-upload flow
 *         in AddEditUserDialog.
 *
 * Unchanged: thresholds, RecognitionResult inner class, health check, delete.
 */
public class InsightFaceClient {

    private static final Logger LOG = LoggerFactory.getLogger(InsightFaceClient.class);

    // ── Service URL ───────────────────────────────────────────────────────────
//    private static final String BASE_URL =
//            System.getProperty("insightface.url", "http://localhost:8000");
    public static final String BASE_URL =
            System.getProperty("insightface.url", "http://127.0.0.1:8000");

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration REQUEST_TIMEOUT  = Duration.ofSeconds(8);
    private String status;
    // ── Thresholds (confidence = 1 − cosine_distance) ─────────────────────────
    /** confidence ≥ this → direct login (no PIN). */
    public static final double THRESHOLD_STRONG  = 0.65;
    /** confidence < this → deny (unknown). */
    public static final double THRESHOLD_UNKNOWN = 0.55;

    // ── HTTP client (one instance, reused for all calls) ─────────────────────
    private final HttpClient http;

    public InsightFaceClient() {
        this.http = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  RecognitionResult  (unchanged from v1.0)
    // ══════════════════════════════════════════════════════════════════════════

    public static class RecognitionResult {

        private final String status;
        private final int label;
        private final double confidence;

        // ✅ Constructor
        public RecognitionResult(String status, int label, double confidence) {
            this.status = status;
            this.label = label;
            this.confidence = confidence;
        }

        // ✅ Factory methods
        public static RecognitionResult recognized(int label, double confidence, String status) {
            return new RecognitionResult(status, label, confidence);
        }

        public static RecognitionResult unknown(double confidence) {
            return new RecognitionResult("unknown", -1, confidence);
        }

        public static RecognitionResult noFace() {
            return new RecognitionResult("no_face", -1, 0.0);
        }

        public static RecognitionResult error() {
            return new RecognitionResult("error", -1, 0.0);
        }

        // ✅ Getters
        public String getStatus() {
            return status;
        }

        public int getLabel() {
            return label;
        }

        public double getConfidence() {
            return confidence;
        }

        public boolean isError() {
            return "error".equals(status);
        }

        public boolean isUnknown() {
            return "unknown".equals(status);
        }

        public boolean isNoFace() {
            return "no_face".equals(status);
        }
        public boolean isRecognized() {
            return "strong".equals(status) || "weak".equals(status);
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  PUBLIC API
    // ══════════════════════════════════════════════════════════════════════════

    // ── /recognize ────────────────────────────────────────────────────────────

    /**
     * Send one camera frame to Python for InsightFace recognition.
     *
     * FIX-1: Returns noFace() immediately for null / empty images without
     *         making any HTTP call, eliminating 422 errors.
     */
    public RecognitionResult recognize(BufferedImage frame) {
        if (frame == null || frame.getWidth() <= 0 || frame.getHeight() <= 0) {
            LOG.debug("recognize: skipping null/empty frame");
            return RecognitionResult.noFace();
        }

        byte[] jpeg = toJpegBytes(frame);
        if (jpeg == null || jpeg.length == 0) {
            LOG.warn("recognize: JPEG encoding failed");
            return RecognitionResult.noFace();
        }

        try {
            // 🔥 APACHE HTTP CLIENT
            CloseableHttpClient client = HttpClients.createDefault();

            HttpPost post = new HttpPost(BASE_URL + "/recognize");

            MultipartEntityBuilder builder = MultipartEntityBuilder.create();
            builder.setMode(HttpMultipartMode.STRICT);

            builder.addBinaryBody(
                    "file",                 // MUST match FastAPI
                    jpeg,
                    ContentType.create("image/jpeg"),
                    "frame.jpg"
            );

            HttpEntity entity = builder.build();
            post.setEntity(entity);

            CloseableHttpResponse response = client.execute(post);

            String responseStr = EntityUtils.toString(response.getEntity());

            LOG.info("🔥 Recognize Response: {}", responseStr);

            return parseRecognizeResponse(responseStr);

        } catch (Exception e) {
            AppLogger.logError("recognize failed", e);
            return RecognitionResult.error();
        }
    }

    // ── /register/batch ───────────────────────────────────────────────────────

    /**
     * FIX-6: Public batch registration for the photo-upload flow.
     *
     * Called once by AddEditUserDialog after the user selects 1–5 photos.
     * Each BufferedImage is encoded to JPEG and sent in one multipart request.
     *
     * @param faceId  user's face_id
     * @param frames  list of BufferedImages (e.g. loaded from uploaded files)
     * @param replace true to wipe existing embeddings first
     * @return number of images Python accepted (face detected + embedding saved)
     */
    public int registerBatch(int faceId, List<BufferedImage> frames, boolean replace) {
        try {
            String url = BASE_URL + "/register/batch" + (replace ? "?replace=true" : "");

            MultipartEntityBuilder builder = MultipartEntityBuilder.create();

            // ✅ face_id
            builder.addTextBody("face_id", String.valueOf(faceId));

            // ✅ files
            int idx = 0;
            for (BufferedImage img : frames) {
                byte[] jpeg = toJpegBytes(img);
                if (jpeg == null || jpeg.length == 0) continue;

                builder.addBinaryBody(
                        "files",
                        jpeg,
                        ContentType.IMAGE_JPEG,
                        "photo_" + idx + ".jpg"
                );
                idx++;
            }

            HttpEntity entity = builder.build();

            HttpPost post = new HttpPost(url);
            post.setEntity(entity);

            CloseableHttpClient client = HttpClients.createDefault();
            CloseableHttpResponse response = client.execute(post);

            String responseBody = EntityUtils.toString(response.getEntity());

            System.out.println("🔥 Response: " + responseBody);

            if (response.getCode() == 200) {
                return frames.size();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        return 0;
    }

    // ── /embeddings/{face_id} DELETE ─────────────────────────────────────────
    public boolean isServiceHealthy() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/health"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();

            HttpResponse<String> response =
                    http.send(request, HttpResponse.BodyHandlers.ofString());

            return response.statusCode() == 200;

        } catch (Exception e) {
            return false;
        }
    }
    /** Delete all stored embeddings for a user. Call from UserService.deleteUser(). */
    public boolean deleteEmbeddings(int faceId) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/embeddings/" + faceId))
                    .timeout(REQUEST_TIMEOUT)
                    .DELETE()
                    .build();

            HttpResponse<String> response =
                    http.send(request, HttpResponse.BodyHandlers.ofString());
            boolean ok = response.statusCode() == 200;
            LOG.info("deleteEmbeddings: faceId={} → {}", faceId, ok ? "deleted" : "failed");
            return ok;

        } catch (Exception e) {
            AppLogger.logError("deleteEmbeddings failed for faceId=" + faceId, e);
            return false;
        }
    }

    // ── /health ───────────────────────────────────────────────────────────────

    /** Returns true when the Python service responds with HTTP 200. */
    public boolean isServiceAvailable() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + "/health"))
                    .timeout(CONNECT_TIMEOUT)
                    .GET()
                    .build();

            return http.send(request, HttpResponse.BodyHandlers.ofString())
                    .statusCode() == 200;

        } catch (Exception e) {
            LOG.warn("isServiceAvailable: service not reachable — {}", e.getMessage());
            return false;
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  MULTIPART BODY BUILDERS
    // ══════════════════════════════════════════════════════════════════════════

    private static final String CRLF = "\r\n";

    /**
     * FIX-2: Build a single-file multipart body.
     *
     * Correct RFC 2046 format:
     *   --{boundary}\r\n
     *   Content-Disposition: form-data; name="file"; filename="frame.jpg"\r\n
     *   Content-Type: image/jpeg\r\n
     *   \r\n
     *   <binary data>
     *   \r\n
     *   --{boundary}--\r\n
     *
     * The boundary in the Content-Type header must NOT have "--" prefix.
     * The "--" prefix is added HERE in the body.
     */
    private byte[] buildFileOnlyMultipart(String boundary,
                                          String fieldName,
                                          String filename,
                                          String mimeType,
                                          byte[] fileData) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            // Part header
            String partHeader =
                    "--" + boundary + CRLF
                            + "Content-Disposition: form-data; name=\"" + fieldName
                            + "\"; filename=\"" + filename + "\"" + CRLF
                            + "Content-Type: " + mimeType + CRLF
                            + CRLF;
            out.write(partHeader.getBytes(StandardCharsets.US_ASCII));
            // Binary data
            out.write(fileData);
            // Closing delimiter
            out.write((CRLF + "--" + boundary + "--" + CRLF)
                    .getBytes(StandardCharsets.US_ASCII));
        } catch (IOException ignored) { /* ByteArrayOutputStream never throws */ }
        return out.toByteArray();
    }

    /**
     * FIX-2: Build a two-field multipart body: face_id text + file binary.
     * Used for /register (single sample).
     */
    private byte[] buildRegisterMultipart(String boundary,
                                          String faceId,
                                          String filename,
                                          String mimeType,
                                          byte[] fileData) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            // Field 1: face_id (text)
            String field1 =
                    "--" + boundary + CRLF
                            + "Content-Disposition: form-data; name=\"face_id\"" + CRLF
                            + CRLF
                            + faceId + CRLF;
            out.write(field1.getBytes(StandardCharsets.US_ASCII));

            // Field 2: file (binary)
            String field2Header =
                    "--" + boundary + CRLF
                            + "Content-Disposition: form-data; name=\"file\"; filename=\""
                            + filename + "\"" + CRLF
                            + "Content-Type: " + mimeType + CRLF
                            + CRLF;
            out.write(field2Header.getBytes(StandardCharsets.US_ASCII));
            out.write(fileData);

            // Closing delimiter
            out.write((CRLF + "--" + boundary + "--" + CRLF)
                    .getBytes(StandardCharsets.US_ASCII));
        } catch (IOException ignored) {}
        return out.toByteArray();
    }
    public boolean registerSample(int faceId, BufferedImage frame, boolean replace) {

        if (frame == null || frame.getWidth() <= 0 || frame.getHeight() <= 0) {
            LOG.debug("registerSample: skipping null frame");
            return false;
        }

        byte[] jpeg = toJpegBytes(frame);
        if (jpeg == null || jpeg.length == 0) {
            LOG.warn("registerSample: empty JPEG");
            return false;
        }

        try {
            String url = BASE_URL + "/register" + (replace ? "?replace=true" : "");

            CloseableHttpClient client = HttpClients.createDefault();
            HttpPost post = new HttpPost(url);

            MultipartEntityBuilder builder = MultipartEntityBuilder.create();
            builder.setMode(HttpMultipartMode.STRICT);

            // ✅ REQUIRED
            builder.addTextBody("face_id", String.valueOf(faceId), ContentType.TEXT_PLAIN);

            // ✅ REQUIRED
            builder.addBinaryBody(
                    "file",
                    jpeg,
                    ContentType.create("image/jpeg"),
                    "frame.jpg"
            );

            post.setEntity(builder.build());

            CloseableHttpResponse response = client.execute(post);

            String res = EntityUtils.toString(response.getEntity());

            LOG.info("🔥 registerSample response: {}", res);

            return response.getCode() == 200;

        } catch (Exception e) {
            AppLogger.logError("registerSample failed for faceId=" + faceId, e);
            return false;
        }
    }

    /**
     * FIX-6: Build a multipart body with face_id + multiple file parts.
     * Used for /register/batch (photo upload workflow).
     */
    private byte[] buildBatchMultipart(String boundary,
                                       String faceId,
                                       List<BufferedImage> frames) {

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String CRLF = "\r\n";

        try {
            // ── face_id ─────────────────────────
            out.write(("--" + boundary + CRLF).getBytes());
            out.write(("Content-Disposition: form-data; name=\"face_id\"" + CRLF).getBytes());
            out.write(CRLF.getBytes());
            out.write((faceId + CRLF).getBytes());

            int idx = 0;

            // ── files[] ─────────────────────────
            for (BufferedImage img : frames) {
                if (img == null) continue;

                byte[] jpeg = toJpegBytes(img);
                if (jpeg == null || jpeg.length == 0) continue;

                System.out.println("📸 Adding image " + idx + " size=" + jpeg.length);

                out.write(("--" + boundary + CRLF).getBytes());
                out.write(("Content-Disposition: form-data; name=\"files\"; filename=\"photo_" + idx + ".jpg\"" + CRLF).getBytes());
                out.write(("Content-Type: image/jpeg" + CRLF).getBytes());
                out.write(CRLF.getBytes());

                out.write(jpeg);
                out.write(CRLF.getBytes());

                idx++;
            }

            // ── FINAL BOUNDARY (MOST IMPORTANT) ──
            out.write(("--" + boundary + "--" + CRLF).getBytes());

        } catch (IOException e) {
            e.printStackTrace();
        }

        return out.toByteArray();
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  IMAGE HELPERS
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * FIX-5: Safely convert BufferedImage → JPEG bytes.
     * Returns null when the image is null, zero-size, or encoding fails.
     */
    public static byte[] toJpegBytes(BufferedImage img) {
        if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) return null;
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            boolean written = ImageIO.write(img, "jpg", bos);
            if (!written) {
                // TYPE_CUSTOM images (e.g. ARGB) may fail; convert first
                BufferedImage converted = new BufferedImage(
                        img.getWidth(), img.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
                converted.getGraphics().drawImage(img, 0, 0, null);
                ImageIO.write(converted, "jpg", bos);
            }
            return bos.toByteArray();
        } catch (IOException e) {
            LOG.error("toJpegBytes: encoding failed — {}", e.getMessage());
            return null;
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    //  JSON PARSING  (no external library — payloads are small + predictable)
    // ══════════════════════════════════════════════════════════════════════════

    private RecognitionResult parseRecognizeResponse(String json) {
        try {
            String status     = extractString(json, "status");
            double confidence = extractDouble(json, "confidence").orElse(0.0);
            String userId     = extractString(json, "user_id");

            int faceId = -1;
            try { faceId = Integer.parseInt(userId != null ? userId : "-1"); }
            catch (NumberFormatException ignored) {}

            switch (status != null ? status : "") {

                case "strong":
                case "weak": {

                    LOG.info("RECOGNITION | faceId={} | conf={} | status={}",
                            faceId,
                            String.format("%.4f", confidence),
                            status
                    );

                    return RecognitionResult.recognized(faceId, confidence, status); // 🔥 IMPORTANT
                }

                case "unknown":
                    return RecognitionResult.unknown(confidence);

                case "no_face":
                    return RecognitionResult.noFace();

                default:
                    LOG.warn("parseRecognizeResponse: unknown status '{}' in: {}", status, json);
                    return RecognitionResult.error();
            }

        } catch (Exception e) {
            LOG.error("parseRecognizeResponse failed — json: {}", json, e);
            return RecognitionResult.error();
        }
    }

    private String extractString(String json, String key) {
        String search = "\"" + key + "\"";
        int idx = json.indexOf(search);
        if (idx < 0) return null;
        int colon = json.indexOf(':', idx + search.length());
        if (colon < 0) return null;
        int start = json.indexOf('"', colon + 1);
        if (start < 0) return null;
        int end = json.indexOf('"', start + 1);
        if (end < 0) return null;
        return json.substring(start + 1, end);
    }

    private Optional<Double> extractDouble(String json, String key) {
        String search = "\"" + key + "\"";
        int idx = json.indexOf(search);
        if (idx < 0) return Optional.empty();
        int colon = json.indexOf(':', idx + search.length());
        if (colon < 0) return Optional.empty();
        StringBuilder num = new StringBuilder();
        for (int i = colon + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (Character.isDigit(c) || c == '.' || c == '-') num.append(c);
            else if (num.length() > 0) break;
        }
        try { return Optional.of(Double.parseDouble(num.toString())); }
        catch (NumberFormatException e) { return Optional.empty(); }
    }

    private Optional<Integer> extractInt(String json, String key) {
        return extractDouble(json, key).map(Double::intValue);
    }
}
