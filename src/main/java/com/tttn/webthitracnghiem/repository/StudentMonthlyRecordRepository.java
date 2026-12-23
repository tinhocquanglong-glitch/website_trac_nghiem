package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.StudentMonthlyRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StudentMonthlyRecordRepository extends JpaRepository<StudentMonthlyRecord, Integer> {
    /** Null teacherId and subjectId are matched with IS NULL, which selects the homeroom book. */
    List<StudentMonthlyRecord> findByStudentIdInAndSemesterAndMonthAndTeacherIdAndSubjectId(
            List<Integer> studentIds, Integer semester, Integer month, String teacherId, Integer subjectId);

    List<StudentMonthlyRecord> findByExamId(Integer examId);

    Optional<StudentMonthlyRecord> findFirstByExamIdAndStudentIdAndTeacherIdAndSubjectIdOrderByIdDesc(
            Integer examId, Integer studentId, String teacherId, Integer subjectId);

    List<StudentMonthlyRecord> findByStudentIdAndSemesterAndMonth(Integer studentId, Integer semester, Integer month);

    List<StudentMonthlyRecord> findByStudentIdInAndSubjectIdAndTeacherId(
            List<Integer> studentIds, Integer subjectId, String teacherId);

    List<StudentMonthlyRecord> findByStudentIdInAndSubjectId(
            List<Integer> studentIds, Integer subjectId);
}
