package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.StudentEssayAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentEssayAnswerRepository extends JpaRepository<StudentEssayAnswer, Integer> {

    List<StudentEssayAnswer> findByResultIdOrderByIdAsc(int resultId);

    List<StudentEssayAnswer> findByExamIdAndStudentIdOrderByIdAsc(int examId, String studentId);

    List<StudentEssayAnswer> findByExamId(int examId);

    List<StudentEssayAnswer> findByExamIdAndStatus(int examId, String status);

    Optional<StudentEssayAnswer> findByResultIdAndQuestionQuesId(int resultId, int questionId);

    long countByExamIdAndStatus(int examId, String status);
}
