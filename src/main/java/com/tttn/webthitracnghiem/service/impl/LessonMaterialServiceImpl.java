package com.tttn.webthitracnghiem.service.impl;

import com.tttn.webthitracnghiem.model.*;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.LessonMaterialRepository;
import com.tttn.webthitracnghiem.repository.LessonRepository;
import com.tttn.webthitracnghiem.service.ILessonMaterialService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
public class LessonMaterialServiceImpl implements ILessonMaterialService {

    private static final Logger log = LoggerFactory.getLogger(LessonMaterialServiceImpl.class);

    private final LessonMaterialRepository lessonMaterialRepository;
    private final LessonRepository lessonRepository;
    private final ClassSubjectAssignmentRepository classSubjectAssignmentRepository;

    @Value("${app.upload.dir:uploads/lectures}")
    private String uploadDir;

    public LessonMaterialServiceImpl(LessonMaterialRepository lessonMaterialRepository,
                                     LessonRepository lessonRepository,
                                     ClassSubjectAssignmentRepository classSubjectAssignmentRepository) {
        this.lessonMaterialRepository = lessonMaterialRepository;
        this.lessonRepository = lessonRepository;
        this.classSubjectAssignmentRepository = classSubjectAssignmentRepository;
    }

    @PostConstruct
    public void init() {
        try {
            Path path = Paths.get(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(path);
            log.info("Initialized lesson material upload directory at: {}", path);
        } catch (IOException e) {
            log.error("Could not initialize upload directory: " + uploadDir, e);
        }
    }

    @Override
    public LessonMaterial uploadMaterial(int lessonId, User currentUser, MultipartFile file, String title, String materialType) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn file bài giảng hoặc tài liệu.");
        }

        String originalFilename = StringUtils.cleanPath(file.getOriginalFilename() != null ? file.getOriginalFilename() : "");
        String ext = "";
        int dotIdx = originalFilename.lastIndexOf('.');
        if (dotIdx >= 0) {
            ext = originalFilename.substring(dotIdx + 1).toLowerCase();
        }

        if (!ext.equals("pptx") && !ext.equals("ppt") && !ext.equals("pdf")) {
            throw new IllegalArgumentException("Định dạng file không được hỗ trợ. Hệ thống chỉ hỗ trợ .pptx, .ppt, .pdf.");
        }

        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bài học có ID: " + lessonId));

        Path targetDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(targetDir);
        } catch (IOException ignored) {
        }

        String storedFileName = UUID.randomUUID().toString() + "_" + System.currentTimeMillis() + "." + ext;
        Path targetLocation = targetDir.resolve(storedFileName);

        try {
            Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RuntimeException("Lỗi lưu trữ file trên máy chủ: " + e.getMessage(), e);
        }

        if (title == null || title.trim().isEmpty()) {
            title = originalFilename;
        }

        if (materialType == null || materialType.trim().isEmpty()) {
            materialType = ext.equals("pdf") ? "DOCUMENT" : "SLIDE";
        }

        School school = currentUser != null ? currentUser.getSchool() : null;
        if (school == null && lesson.getChapter() != null) {
            school = lesson.getChapter().getSchool();
        }

        LessonMaterial material = new LessonMaterial(
                lesson,
                currentUser,
                school,
                title.trim(),
                originalFilename,
                storedFileName,
                ext,
                materialType.trim().toUpperCase(),
                file.getSize()
        );

        return lessonMaterialRepository.save(material);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LessonMaterial> getMaterialsForTeacher(int lessonId, String teacherId) {
        return lessonMaterialRepository.findByLessonIdAndTeacherIdActive(lessonId, teacherId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LessonMaterial> getSharedMaterialsForTeacher(int lessonId, String teacherId) {
        if (teacherId == null || teacherId.isBlank()) {
            return lessonMaterialRepository.findByLessonIdActive(lessonId);
        }
        return lessonMaterialRepository.findByLessonIdAndTeacherIdNotActive(lessonId, teacherId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LessonMaterial> getMaterialsForLesson(int lessonId) {
        return lessonMaterialRepository.findByLessonIdActive(lessonId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LessonMaterial> getMaterialsForStudent(int lessonId, User student) {
        if (student == null) {
            return Collections.emptyList();
        }

        boolean isStaff = student.getRoles() != null && student.getRoles().stream()
                .anyMatch(r -> "ROLE_ADMIN".equals(r.getRoleName()) || "ROLE_SCHOOL_ADMIN".equals(r.getRoleName()));
        if (isStaff) {
            return lessonMaterialRepository.findByLessonIdActive(lessonId);
        }

        boolean isTeacher = student.getRoles() != null && student.getRoles().stream()
                .anyMatch(r -> "ROLE_TEACHER".equals(r.getRoleName()));
        if (isTeacher) {
            List<LessonMaterial> teacherMaterials = lessonMaterialRepository.findByLessonIdAndTeacherIdActive(lessonId, student.getId());
            if (teacherMaterials.isEmpty()) {
                Lesson lesson = lessonRepository.findById(lessonId).orElse(null);
                if (lesson != null && lesson.getTemplateLesson() != null) {
                    teacherMaterials = lessonMaterialRepository
                            .findByLessonIdAndTeacherIdActive(lesson.getTemplateLesson().getId(), student.getId());
                }
            }
            return teacherMaterials;
        }

        StudentTrackingClass trackingClass = student.getTrackingClass();
        if (trackingClass != null) {
            Lesson lesson = lessonRepository.findById(lessonId).orElse(null);
            if (lesson != null && lesson.getChapter() != null && lesson.getChapter().getSubjectClasses() != null) {
                Subject subject = lesson.getChapter().getSubjectClasses().getSubject();
                if (subject != null) {
                    Optional<ClassSubjectAssignment> assignment = classSubjectAssignmentRepository
                            .findByTrackingClassIdAndSubjectId(trackingClass.getId(), subject.getId());
                    if (assignment.isPresent() && assignment.get().getTeacher() != null) {
                        String assignedTeacherId = assignment.get().getTeacher().getId();
                        List<LessonMaterial> materials = lessonMaterialRepository
                                .findByLessonIdAndTeacherIdActive(lessonId, assignedTeacherId);
                        if (materials.isEmpty() && lesson.getTemplateLesson() != null) {
                            materials = lessonMaterialRepository
                                    .findByLessonIdAndTeacherIdActive(lesson.getTemplateLesson().getId(), assignedTeacherId);
                        }
                        return materials;
                    }
                }
            }
            return Collections.emptyList();
        }

        return Collections.emptyList();
    }

    @Override
    public void deleteMaterial(int materialId, User currentUser, boolean isAdmin) {
        LessonMaterial material = lessonMaterialRepository.findById(materialId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài liệu có ID: " + materialId));

        if (!isAdmin && (currentUser == null || !material.getTeacher().getId().equals(currentUser.getId()))) {
            throw new SecurityException("Bạn không có quyền xóa tài liệu này.");
        }

        material.setStatus(0);
        lessonMaterialRepository.save(material);
    }

    @Override
    @Transactional(readOnly = true)
    public LessonMaterial getById(int materialId) {
        return lessonMaterialRepository.findActiveById(materialId).orElse(null);
    }

    @Override
    public Resource loadFileAsResource(LessonMaterial material) {
        try {
            Path filePath = Paths.get(uploadDir).toAbsolutePath().resolve(material.getStoredFileName()).normalize();
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new RuntimeException("File không tồn tại trên hệ thống hoặc không thể đọc.");
            }
        } catch (MalformedURLException e) {
            throw new RuntimeException("Đường dẫn file không hợp lệ.", e);
        }
    }

    @Override
    public String getUploadDirectory() {
        return uploadDir;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getAssignedClassNamesForTeacher(int lessonId, String teacherId) {
        Lesson lesson = lessonRepository.findById(lessonId).orElse(null);
        if (lesson == null || lesson.getChapter() == null || lesson.getChapter().getSubjectClasses() == null) {
            return List.of();
        }
        Subject subject = lesson.getChapter().getSubjectClasses().getSubject();
        if (subject == null) {
            return List.of();
        }
        List<ClassSubjectAssignment> assignments = classSubjectAssignmentRepository
                .findByTeacherIdAndSubjectId(teacherId, subject.getId());
        return assignments.stream()
                .map(a -> a.getTrackingClass().getClassName())
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }
}
