package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.Subject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SubjectRepository extends JpaRepository<Subject, Integer> {
    @Query(value = "SELECT * FROM subject WHERE (subject.status IS NULL OR subject.status != 0) AND subject.name LIKE %:name%",
            countQuery = "SELECT COUNT(*) FROM subject WHERE (subject.status IS NULL OR subject.status != 0) AND subject.name LIKE %:name%",
            nativeQuery = true)
    Page<Subject> findAllByName(@Param("name") String name, Pageable pageable);

    @Query("SELECT s FROM Subject s LEFT JOIN s.school sch WHERE (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false) ORDER BY s.name ASC")
    List<Subject> findAllActive();

    @Query(value = "SELECT s FROM Subject s LEFT JOIN s.school sch WHERE (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false)",
            countQuery = "SELECT COUNT(s) FROM Subject s LEFT JOIN s.school sch WHERE (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false)")
    Page<Subject> findAllActive(Pageable pageable);

    @Query("SELECT s FROM Subject s LEFT JOIN s.school sch WHERE (sch.id = :schoolId OR sch.id IS NULL) AND (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false) ORDER BY s.name ASC")
    List<Subject> findBySchoolIdOrGlobal(@Param("schoolId") Integer schoolId);

    @Query("SELECT s FROM Subject s WHERE s.school IS NULL AND (s.status IS NULL OR s.status != 0) ORDER BY s.name ASC")
    List<Subject> findGlobalSubjects();

    @Query("SELECT s FROM Subject s LEFT JOIN s.school sch WHERE sch.id = :schoolId AND (s.status IS NULL OR s.status != 0) AND sch.deleted = false ORDER BY s.name ASC")
    List<Subject> findBySchoolIdOrderByNameAsc(@Param("schoolId") Integer schoolId);

    @Query(value = "SELECT s FROM Subject s LEFT JOIN s.school sch WHERE (sch.id = :schoolId OR sch.id IS NULL) AND (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false) AND LOWER(s.name) LIKE LOWER(CONCAT('%', :name, '%'))",
            countQuery = "SELECT COUNT(s) FROM Subject s LEFT JOIN s.school sch WHERE (sch.id = :schoolId OR sch.id IS NULL) AND (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false) AND LOWER(s.name) LIKE LOWER(CONCAT('%', :name, '%'))")
    Page<Subject> findByNameAndSchoolOrGlobal(@Param("name") String name, @Param("schoolId") Integer schoolId, Pageable pageable);

    @Query(value = "SELECT s FROM Subject s LEFT JOIN s.school sch WHERE (sch.id = :schoolId OR sch.id IS NULL) AND (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false)",
            countQuery = "SELECT COUNT(s) FROM Subject s LEFT JOIN s.school sch WHERE (sch.id = :schoolId OR sch.id IS NULL) AND (s.status IS NULL OR s.status != 0) AND (sch.id IS NULL OR sch.deleted = false)")
    Page<Subject> findAllBySchoolOrGlobal(@Param("schoolId") Integer schoolId, Pageable pageable);

    @Query("SELECT DISTINCT s FROM Subject s JOIN s.subjectClasses sc JOIN sc.classes c LEFT JOIN s.school sch " +
           "WHERE (s.status IS NULL OR s.status != 0) " +
           "AND (:schoolId IS NULL OR sch.id IS NULL OR sch.id = :schoolId) " +
           "AND (sch.id IS NULL OR sch.deleted = false) " +
           "AND (:schoolId IS NULL OR sc.school.id IS NULL OR sc.school.id = :schoolId) " +
           "AND (c.grade = :grade OR (c.grade IS NULL AND c.id = :grade)) " +
           "ORDER BY s.name ASC")
    List<Subject> findByGradeAndSchoolOrGlobal(@Param("grade") Integer grade, @Param("schoolId") Integer schoolId);
}
