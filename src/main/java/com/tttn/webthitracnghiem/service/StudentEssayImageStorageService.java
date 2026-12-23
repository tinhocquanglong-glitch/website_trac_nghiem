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
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Service lưu trữ và quản lý ảnh chụp bài làm tự luận do học sinh gửi lên khi làm bài thi.
 */
@Service
public class StudentEssayImageStorageService {
    private static final Logger log = LoggerFactory.getLogger(StudentEssayImageStorageService.class);
    private static final long MAX_IMAGE_SIZE = 15L * 1024L * 1024L; // 15MB
    private static final Set<String> ALLOWED_EXTS = Set.of("png", "jpg", "jpeg", "gif", "webp", "bmp");

    @Value("${app.upload.exam-essays-dir:uploads/exam-essays}")
    private String baseUploadDir;

    public StudentEssayImageStorageService() {
        this.baseUploadDir = "uploads/exam-essays";
    }

    public StudentEssayImageStorageService(String baseUploadDir) {
        this.baseUploadDir = baseUploadDir != null ? baseUploadDir : "uploads/exam-essays";
    }

    public String storeImage(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File ảnh rỗng");
        }
        String originalFilename = file.getOriginalFilename();
        String ext = "jpg";
        if (originalFilename != null && originalFilename.contains(".")) {
            ext = originalFilename.substring(originalFilename.lastIndexOf('.') + 1);
        }
        return storeImage(file.getBytes(), ext, originalFilename);
    }

    public String storeImage(byte[] data, String extension, String originalFilename) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("Dữ liệu ảnh rỗng");
        }
        if (data.length > MAX_IMAGE_SIZE) {
            throw new IllegalArgumentException("Dung lượng ảnh vượt quá giới hạn 15 MB");
        }

        String ext = normalizeExtension(extension, data);
        String filename = "essay_" + System.currentTimeMillis() + "_"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8) + "." + ext;

        try {
            Path targetDir = Paths.get(baseUploadDir).toAbsolutePath().normalize();
            Files.createDirectories(targetDir);

            Path targetPath = targetDir.resolve(filename).normalize();
            if (!targetPath.startsWith(targetDir)) {
                throw new SecurityException("Phát hiện đường dẫn không an toàn: " + filename);
            }

            Files.write(targetPath, data);
            log.info("Saved student essay image to disk: {}", targetPath);
            return "/uploads/exam-essays/" + filename;
        } catch (IOException e) {
            log.error("Failed to save student essay image: {}", e.getMessage(), e);
            throw new RuntimeException("Không thể lưu ảnh bài làm tự luận", e);
        }
    }

    private String normalizeExtension(String extension, byte[] data) {
        String ext = extension != null ? extension.trim().toLowerCase(Locale.ROOT) : "";
        if (ext.startsWith(".")) {
            ext = ext.substring(1);
        }
        if (!ALLOWED_EXTS.contains(ext)) {
            ext = detectExtensionFromMagicBytes(data);
        }
        return ext;
    }

    private String detectExtensionFromMagicBytes(byte[] data) {
        if (data != null && data.length >= 3) {
            if (data[0] == (byte) 0xFF && data[1] == (byte) 0xD8 && data[2] == (byte) 0xFF) return "jpg";
            if (data[0] == (byte) 0x89 && data[1] == (byte) 0x50 && data[2] == (byte) 0x4E) return "png";
            if (data[0] == (byte) 0x47 && data[1] == (byte) 0x49 && data[2] == (byte) 0x46) return "gif";
            if (data[0] == (byte) 0x52 && data[1] == (byte) 0x49 && data[2] == (byte) 0x46) return "webp";
        }
        return "jpg";
    }
}
