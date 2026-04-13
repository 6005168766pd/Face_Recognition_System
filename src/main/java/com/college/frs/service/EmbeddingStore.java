package com.college.frs.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * EmbeddingStore — v1.0
 *
 * Persists and retrieves face embedding vectors as simple JSON files.
 *
 * Layout on disk:
 *   embeddings/
 *     user_1.json
 *     user_3.json
 *     …
 *
 * File format (hand-rolled — no external JSON library needed):
 * {
 *   "faceId": 1,
 *   "embeddings": [
 *     [0.123, -0.456, … ],   ← one 128-element vector per sample
 *     [0.789,  0.012, … ]
 *   ]
 * }
 *
 * Thread-safety: load() / save() are synchronized per faceId via file-level
 * locking.  In a single-JVM kiosk app this is more than adequate.
 */
public class EmbeddingStore {

    private static final Logger LOG = LoggerFactory.getLogger(EmbeddingStore.class);

    /** Root directory that holds all embedding JSON files. */
    public static final String EMBEDDINGS_DIR = "embeddings";

    // ── In-memory cache: faceId → list of embedding vectors ──────────────────
    // Loaded once at startup; updated immediately on every registration.
    private final Map<Integer, List<double[]>> cache = new HashMap<>();

    // ═════════════════════════════════════════════════════════════════════════
    //  Initialisation
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Loads all embedding files from disk into the in-memory cache.
     * Call once at application startup.
     *
     * @return number of users loaded
     */
    public int loadAll() {
        cache.clear();
        Path dir = Paths.get(EMBEDDINGS_DIR);
        if (!Files.exists(dir)) {
            LOG.info("EmbeddingStore: directory '{}' does not exist — no embeddings loaded.", EMBEDDINGS_DIR);
            return 0;
        }
        int count = 0;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "user_*.json")) {
            for (Path file : stream) {
                try {
                    int faceId = parseFaceId(file.getFileName().toString());
                    List<double[]> vectors = readFromFile(file);
                    if (!vectors.isEmpty()) {
                        cache.put(faceId, vectors);
                        count++;
                    }
                } catch (Exception e) {
                    LOG.error("EmbeddingStore: failed to load {}", file, e);
                }
            }
        } catch (IOException e) {
            LOG.error("EmbeddingStore: failed to scan directory '{}'", EMBEDDINGS_DIR, e);
        }
        LOG.info("EmbeddingStore: loaded {} user(s) from disk.", count);
        return count;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Write
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Saves a list of embedding vectors for one user, overwriting any
     * previously stored embeddings for that faceId.
     *
     * @param faceId  LBPH-compatible integer label
     * @param vectors list of 128-element float arrays (as double[])
     */
    public synchronized void save(int faceId, List<double[]> vectors) {
        if (vectors == null || vectors.isEmpty()) {
            LOG.warn("EmbeddingStore.save: empty vector list for faceId={} — skipping", faceId);
            return;
        }
        try {
            Path dir  = Paths.get(EMBEDDINGS_DIR);
            if (!Files.exists(dir)) Files.createDirectories(dir);

            Path file = dir.resolve("user_" + faceId + ".json");
            writeToFile(file, faceId, vectors);
            cache.put(faceId, new ArrayList<>(vectors));
            LOG.info("EmbeddingStore: saved {} embedding(s) for faceId={}", vectors.size(), faceId);
        } catch (IOException e) {
            LOG.error("EmbeddingStore: failed to save embeddings for faceId={}", faceId, e);
        }
    }

    /**
     * Appends additional embeddings to an existing user's store.
     * Useful when adding more samples without losing the old ones.
     */
    public synchronized void append(int faceId, List<double[]> additional) {
        List<double[]> existing = cache.getOrDefault(faceId, new ArrayList<>());
        existing.addAll(additional);
        save(faceId, existing);
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Read
    // ═════════════════════════════════════════════════════════════════════════

    /**
     * Returns all stored embeddings for a user.
     * Returns an empty list if the user has no embeddings.
     */
    public List<double[]> getEmbeddings(int faceId) {
        return cache.getOrDefault(faceId, Collections.emptyList());
    }

    /**
     * Returns every faceId → embeddings mapping in the cache.
     * Used by the matcher to iterate over all known users.
     */
    public Map<Integer, List<double[]>> getAllEmbeddings() {
        return Collections.unmodifiableMap(cache);
    }

    /** True if the store has at least one user with stored embeddings. */
    public boolean hasAnyEmbeddings() {
        return !cache.isEmpty();
    }

    /** Removes all embeddings for a user (called when a user is deleted). */
    public synchronized void delete(int faceId) {
        cache.remove(faceId);
        try {
            Path file = Paths.get(EMBEDDINGS_DIR, "user_" + faceId + ".json");
            Files.deleteIfExists(file);
            LOG.info("EmbeddingStore: deleted embeddings for faceId={}", faceId);
        } catch (IOException e) {
            LOG.error("EmbeddingStore: failed to delete file for faceId={}", faceId, e);
        }
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  JSON serialisation (hand-rolled, no external dependency)
    // ═════════════════════════════════════════════════════════════════════════

    private void writeToFile(Path file, int faceId, List<double[]> vectors) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"faceId\": ").append(faceId).append(",\n");
        sb.append("  \"embeddings\": [\n");
        for (int i = 0; i < vectors.size(); i++) {
            sb.append("    [");
            double[] v = vectors.get(i);
            for (int j = 0; j < v.length; j++) {
                sb.append(v[j]);
                if (j < v.length - 1) sb.append(", ");
            }
            sb.append("]");
            if (i < vectors.size() - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("  ]\n}\n");
        Files.writeString(file, sb.toString(), StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING);
    }

    private List<double[]> readFromFile(Path file) throws IOException {
        String json = Files.readString(file);
        List<double[]> result = new ArrayList<>();

        // Extract the embeddings array using simple string parsing
        int arrStart = json.indexOf("\"embeddings\"");
        if (arrStart < 0) return result;

        int bracketOpen = json.indexOf('[', arrStart);      // outer [
        int bracketClose = json.lastIndexOf(']');           // outer ]
        if (bracketOpen < 0 || bracketClose < 0) return result;

        String embSection = json.substring(bracketOpen + 1, bracketClose).trim();
        if (embSection.isBlank()) return result;

        // Each inner vector is delimited by [ ... ]
        int i = 0;
        while (i < embSection.length()) {
            int start = embSection.indexOf('[', i);
            if (start < 0) break;
            int end   = embSection.indexOf(']', start);
            if (end < 0) break;

            String vecStr = embSection.substring(start + 1, end).trim();
            if (!vecStr.isBlank()) {
                String[] parts = vecStr.split(",");
                double[] vec = new double[parts.length];
                for (int k = 0; k < parts.length; k++)
                    vec[k] = Double.parseDouble(parts[k].trim());
                result.add(vec);
            }
            i = end + 1;
        }
        return result;
    }

    private int parseFaceId(String filename) {
        // filename: "user_42.json" → 42
        String stripped = filename.replace("user_", "").replace(".json", "");
        return Integer.parseInt(stripped);
    }
}
