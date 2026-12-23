package com.tttn.webthitracnghiem.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Handles persistent storage, retrieval, and validation of lesson plan images
 * (both uploaded via editor and extracted from imported Word documents).
 */
@Service
public class LessonPlanImageStorageService {
    private static final Logger log = LoggerFactory.getLogger(LessonPlanImageStorageService.class);
    private static final long MAX_IMAGE_SIZE = 15L * 1024L * 1024L; // 15MB
    private static final Set<String> ALLOWED_EXTS = Set.of("png", "jpg", "jpeg", "gif", "webp", "bmp");

    @Value("${app.upload.lesson-plan-dir:uploads/lesson-plans}")
    private String baseUploadDir;

    public LessonPlanImageStorageService() {
        this.baseUploadDir = "uploads/lesson-plans";
    }

    public LessonPlanImageStorageService(String baseUploadDir) {
        this.baseUploadDir = baseUploadDir != null ? baseUploadDir : "uploads/lesson-plans";
    }

    public String getBaseUploadDir() {
        return baseUploadDir;
    }

    public void setBaseUploadDir(String baseUploadDir) {
        this.baseUploadDir = baseUploadDir;
    }

    /**
     * Stores image binary data to disk and returns its accessible web URL.
     */
    public String storeImage(byte[] data, String extension, String originalFilename) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("Dữ liệu ảnh rỗng");
        }
        if (data.length > MAX_IMAGE_SIZE) {
            throw new IllegalArgumentException("Dung lượng ảnh vượt quá giới hạn 15 MB");
        }

        String ext = normalizeExtension(extension, data);
        String filename = "img_" + System.currentTimeMillis() + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8) + "." + ext;

        try {
            Path targetDir = Paths.get(baseUploadDir, "images").toAbsolutePath().normalize();
            Files.createDirectories(targetDir);
            Path targetFile = targetDir.resolve(filename);
            Files.write(targetFile, data);
            log.info("Saved lesson plan image: {} ({} bytes)", targetFile, data.length);
            return "/uploads/lesson-plans/images/" + filename;
        } catch (IOException e) {
            log.error("Failed to save lesson plan image: " + filename, e);
            throw new IllegalStateException("Không thể lưu file ảnh: " + e.getMessage());
        }
    }

    /**
     * Stores an uploaded MultipartFile.
     */
    public String storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File ảnh không được rỗng");
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new IllegalArgumentException("Dung lượng ảnh vượt quá giới hạn 15 MB");
        }
        String contentType = file.getContentType();
        String originalName = file.getOriginalFilename();
        String ext = extractExtension(originalName, contentType);
        try {
            return storeImage(file.getBytes(), ext, originalName);
        } catch (IOException e) {
            throw new IllegalStateException("Không thể đọc file ảnh tải lên", e);
        }
    }

    /**
     * Loads raw image bytes given an image URL, relative path, or data URI.
     */
    public byte[] loadImage(String src) {
        if (src == null || src.isBlank()) return null;
        src = src.trim();

        // 1. Data URI: data:image/...;base64,...
        if (src.startsWith("data:image/") && src.contains("base64,")) {
            try {
                String base64Data = src.substring(src.indexOf("base64,") + 7).trim();
                return Base64.getDecoder().decode(base64Data);
            } catch (Exception e) {
                log.warn("Failed to decode base64 image data", e);
                return null;
            }
        }

        // 2. Relative or local URL starting with /uploads/lesson-plans/
        if (src.startsWith("/uploads/lesson-plans/") || src.startsWith("uploads/lesson-plans/")) {
            String rel = src.replaceFirst("^/?uploads/lesson-plans/", "");
            Path path = Paths.get(baseUploadDir).resolve(rel).toAbsolutePath().normalize();
            if (Files.exists(path) && Files.isRegularFile(path)) {
                try {
                    return Files.readAllBytes(path);
                } catch (IOException e) {
                    log.warn("Failed to read image file: {}", path, e);
                }
            }
        }

        // 3. Fallback: check uploads/lectures or static img
        if (src.startsWith("/uploads/lectures/") || src.startsWith("uploads/lectures/")) {
            String rel = src.replaceFirst("^/?uploads/lectures/", "");
            Path path = Paths.get("uploads/lectures").resolve(rel).toAbsolutePath().normalize();
            if (Files.exists(path) && Files.isRegularFile(path)) {
                try {
                    return Files.readAllBytes(path);
                } catch (IOException ignored) {}
            }
        }

        if (src.startsWith("/img/")) {
            String rel = src.substring(5);
            Path path = Paths.get("src/main/resources/static/img").resolve(rel).toAbsolutePath().normalize();
            if (Files.exists(path) && Files.isRegularFile(path)) {
                try {
                    return Files.readAllBytes(path);
                } catch (IOException ignored) {}
            }
        }

        return null;
    }

    private String extractExtension(String filename, String contentType) {
        if (filename != null && filename.contains(".")) {
            String ext = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            if (ALLOWED_EXTS.contains(ext)) return ext;
        }
        if (contentType != null && contentType.startsWith("image/")) {
            String sub = contentType.substring(6).toLowerCase(Locale.ROOT);
            if (sub.equals("jpeg")) return "jpg";
            if (ALLOWED_EXTS.contains(sub)) return sub;
        }
        return "png";
    }

    private String normalizeExtension(String ext, byte[] data) {
        if (ext != null) {
            String clean = ext.replace(".", "").trim().toLowerCase(Locale.ROOT);
            if (clean.equals("jpeg")) clean = "jpg";
            if (ALLOWED_EXTS.contains(clean)) return clean;
        }
        // Infer by magic bytes
        if (data != null && data.length >= 8) {
            if ((data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47) return "png";
            if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) return "jpg";
            if (data[0] == 0x47 && data[1] == 0x49 && data[2] == 0x46) return "gif";
            if (data[0] == 0x52 && data[1] == 0x49 && data[2] == 0x46 && data[3] == 0x46) return "webp";
            if (data[0] == 0x42 && data[1] == 0x4D) return "bmp";
        }
        return "png";
    }
}
