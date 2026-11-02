package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.LessonMaterial;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.service.ILessonMaterialService;
import com.tttn.webthitracnghiem.service.IUserService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Controller
public class LessonMaterialController {

    private final ILessonMaterialService lessonMaterialService;
    private final IUserService userService;

    public LessonMaterialController(ILessonMaterialService lessonMaterialService, IUserService userService) {
        this.lessonMaterialService = lessonMaterialService;
        this.userService = userService;
    }

    private User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        String username = auth.getName();
        if (auth.getPrincipal() instanceof UserDetails) {
            username = ((UserDetails) auth.getPrincipal()).getUsername();
        }
        return userService.findById(username);
    }

    private boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_SCHOOL_ADMIN".equals(a.getAuthority()));
    }

    @PostMapping("/curriculum/lessons/{lessonId}/materials")
    @ResponseBody
    public ResponseEntity<?> uploadMaterials(@PathVariable int lessonId,
                                             @RequestParam("files") MultipartFile[] files,
                                             @RequestParam(value = "title", required = false) String title,
                                             @RequestParam(value = "materialType", required = false) String materialType) {
        User user = currentUser();
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "Bạn cần đăng nhập để tải lên tài liệu."));
        }

        if (files == null || files.length == 0) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Vui lòng chọn ít nhất một file."));
        }

        List<Map<String, Object>> uploaded = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        for (MultipartFile file : files) {
            if (file.isEmpty()) continue;
            try {
                LessonMaterial mat = lessonMaterialService.uploadMaterial(lessonId, user, file, title, materialType);
                Map<String, Object> map = new HashMap<>();
                map.put("id", mat.getId());
                map.put("title", mat.getTitle());
                map.put("originalFileName", mat.getOriginalFileName());
                map.put("storedFileName", mat.getStoredFileName());
                map.put("fileType", mat.getFileType());
                map.put("materialType", mat.getMaterialType());
                map.put("fileSize", mat.getFormattedFileSize());
                map.put("teacherName", mat.getTeacher() != null ? mat.getTeacher().getFullName() : "");
                map.put("uploadDate", mat.getUploadDate() != null ? mat.getUploadDate().toString() : "");
                uploaded.add(map);
            } catch (Exception e) {
                errors.add(file.getOriginalFilename() + ": " + e.getMessage());
            }
        }

        if (uploaded.isEmpty() && !errors.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", String.join("; ", errors)));
        }

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Đã tải lên thành công " + uploaded.size() + " file.",
                "uploaded", uploaded,
                "errors", errors
        ));
    }

    @GetMapping("/api/curriculum/lessons/{lessonId}/materials")
    @ResponseBody
    public ResponseEntity<?> getMaterials(@PathVariable int lessonId) {
        User user = currentUser();
        boolean admin = isAdmin();
        List<LessonMaterial> materials = lessonMaterialService.getMaterialsForLesson(lessonId);
        List<String> assignedClasses = user != null
                ? lessonMaterialService.getAssignedClassNamesForTeacher(lessonId, user.getId())
                : List.of();

        List<Map<String, Object>> allList = new ArrayList<>();
        List<Map<String, Object>> myList = new ArrayList<>();
        List<Map<String, Object>> sharedList = new ArrayList<>();

        for (LessonMaterial mat : materials) {
            Map<String, Object> map = new HashMap<>();
            map.put("id", mat.getId());
            map.put("title", mat.getTitle());
            map.put("originalFileName", mat.getOriginalFileName());
            map.put("storedFileName", mat.getStoredFileName());
            map.put("fileType", mat.getFileType());
            map.put("materialType", mat.getMaterialType());
            map.put("fileSize", mat.getFormattedFileSize());
            map.put("teacherId", mat.getTeacher() != null ? mat.getTeacher().getId() : "");
            map.put("teacherName", mat.getTeacher() != null ? mat.getTeacher().getFullName() : "");
            map.put("uploadDate", mat.getUploadDate() != null ? mat.getUploadDate().toString() : "");

            boolean isMine = (user != null && mat.getTeacher() != null && user.getId().equals(mat.getTeacher().getId()));
            boolean canDelete = admin || isMine;
            map.put("isMine", isMine);
            map.put("canDelete", canDelete);

            allList.add(map);
            if (isMine) {
                myList.add(map);
            } else {
                sharedList.add(map);
            }
        }

        Map<String, Object> response = new HashMap<>();
        response.put("materials", allList);
        response.put("myMaterials", myList);
        response.put("sharedMaterials", sharedList);
        response.put("assignedClasses", assignedClasses);
        response.put("currentUserId", user != null ? user.getId() : "");
        response.put("currentUserName", user != null ? user.getFullName() : "");
        response.put("isAdmin", admin);

        return ResponseEntity.ok(response);
    }

    @PostMapping("/curriculum/lessons/materials/{materialId}/delete")
    @ResponseBody
    public ResponseEntity<?> deleteMaterial(@PathVariable int materialId) {
        User user = currentUser();
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "Bạn cần đăng nhập."));
        }
        try {
            lessonMaterialService.deleteMaterial(materialId, user, isAdmin());
            return ResponseEntity.ok(Map.of("success", true, "message", "Đã xóa tài liệu thành công."));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }

    @GetMapping("/lesson-materials/{id}/download")
    public ResponseEntity<Resource> downloadMaterial(@PathVariable int id) {
        LessonMaterial material = lessonMaterialService.getById(id);
        if (material == null) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = lessonMaterialService.loadFileAsResource(material);

        String filename = material.getOriginalFileName();
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + encodedFilename + "\"; filename*=UTF-8''" + encodedFilename)
                .body(resource);
    }
}
