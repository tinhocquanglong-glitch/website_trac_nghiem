package com.tttn.webthitracnghiem.api;

import com.tttn.webthitracnghiem.service.StudentEssayImageStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/exam")
public class StudentEssayApiController {

    @Autowired
    private StudentEssayImageStorageService essayImageStorageService;

    @PostMapping("/upload-essay-image")
    public ResponseEntity<?> uploadEssayImage(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Vui lòng chọn file ảnh bài làm."));
        }
        try {
            String url = essayImageStorageService.storeImage(file);
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "url", url,
                    "fileName", file.getOriginalFilename() != null ? file.getOriginalFilename() : "image.jpg"
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(500).body(Map.of("success", false, "message", "Lỗi tải ảnh lên: " + ex.getMessage()));
        }
    }
}
