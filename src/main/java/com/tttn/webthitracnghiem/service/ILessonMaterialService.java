package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.LessonMaterial;
import com.tttn.webthitracnghiem.model.User;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ILessonMaterialService {
    LessonMaterial uploadMaterial(int lessonId, User currentUser, MultipartFile file, String title, String materialType);
    List<LessonMaterial> getMaterialsForTeacher(int lessonId, String teacherId);
    List<LessonMaterial> getSharedMaterialsForTeacher(int lessonId, String teacherId);
    List<LessonMaterial> getMaterialsForLesson(int lessonId);
    List<LessonMaterial> getMaterialsForStudent(int lessonId, User student);
    void deleteMaterial(int materialId, User currentUser, boolean isAdmin);
    LessonMaterial getById(int materialId);
    Resource loadFileAsResource(LessonMaterial material);
    String getUploadDirectory();
    List<String> getAssignedClassNamesForTeacher(int lessonId, String teacherId);
}
