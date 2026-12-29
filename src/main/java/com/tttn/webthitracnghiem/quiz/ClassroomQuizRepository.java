package com.tttn.webthitracnghiem.quiz;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ClassroomQuizRepository extends JpaRepository<ClassroomQuiz, Integer> {
    @Query("select q.id, q.title, q.subjectId, q.questionCount, q.gradeId, q.preferredMode, q.questionSeconds "
            + "from ClassroomQuiz q where q.ownerId = :owner order by q.updatedAt desc")
    List<Object[]> list(@Param("owner") String owner);
}
