package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.LessonMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface LessonMaterialRepository extends JpaRepository<LessonMaterial, Integer> {

    @Query("SELECT lm FROM LessonMaterial lm WHERE lm.lesson.id = :lessonId AND (lm.status IS NULL OR lm.status != 0) ORDER BY lm.uploadDate DESC")
    List<LessonMaterial> findByLessonIdActive(@Param("lessonId") int lessonId);

    @Query("SELECT lm FROM LessonMaterial lm WHERE lm.lesson.id = :lessonId AND lm.teacher.id = :teacherId AND (lm.status IS NULL OR lm.status != 0) ORDER BY lm.uploadDate DESC")
    List<LessonMaterial> findByLessonIdAndTeacherIdActive(@Param("lessonId") int lessonId, @Param("teacherId") String teacherId);

    @Query("SELECT lm FROM LessonMaterial lm WHERE lm.lesson.id = :lessonId AND lm.teacher.id != :teacherId AND (lm.status IS NULL OR lm.status != 0) ORDER BY lm.uploadDate DESC")
    List<LessonMaterial> findByLessonIdAndTeacherIdNotActive(@Param("lessonId") int lessonId, @Param("teacherId") String teacherId);

    @Query("SELECT lm FROM LessonMaterial lm WHERE lm.lesson.id = :lessonId AND lm.teacher.id IN :teacherIds AND (lm.status IS NULL OR lm.status != 0) ORDER BY lm.uploadDate DESC")
    List<LessonMaterial> findByLessonIdAndTeacherIdInActive(@Param("lessonId") int lessonId, @Param("teacherIds") Collection<String> teacherIds);

    @Query("SELECT lm FROM LessonMaterial lm WHERE lm.id = :id AND (lm.status IS NULL OR lm.status != 0)")
    Optional<LessonMaterial> findActiveById(@Param("id") int id);

    @Query("SELECT COUNT(lm) FROM LessonMaterial lm WHERE lm.lesson.id = :lessonId AND (lm.status IS NULL OR lm.status != 0)")
    long countByLessonIdActive(@Param("lessonId") int lessonId);

    @Query("SELECT COUNT(lm) FROM LessonMaterial lm WHERE lm.lesson.id = :lessonId AND lm.teacher.id = :teacherId AND (lm.status IS NULL OR lm.status != 0)")
    long countByLessonIdAndTeacherIdActive(@Param("lessonId") int lessonId, @Param("teacherId") String teacherId);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM LessonMaterial lm WHERE lm.lesson.id = :lessonId")
    void deleteByLessonId(@Param("lessonId") int lessonId);
}
