package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.Result;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

@Repository
public interface ResultRepository extends JpaRepository<Result, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Result r where r.id = :id")
    Optional<Result> findForGrading(@Param("id") Integer id);

    @Query(value = "SELECT r.* \n" +
            "FROM result r\n" +
            "INNER JOIN (\n" +
            "    SELECT username, id_exam, MAX(mark) AS max_mark\n" +
            "    FROM result\n" +
            "    GROUP BY username, id_exam\n" +
            ") sub ON r.username = sub.username AND r.id_exam = sub.id_exam AND r.mark = sub.max_mark\n" +
            "ORDER BY r.mark DESC\n" +
            "LIMIT 10", nativeQuery = true)
    List<Result> findTopTen();

    @Query(value = "SELECT * FROM result where username = :id ", nativeQuery = true)
    List<Result> findByHistory(@Param("id") String id);

    @Query(value = "SELECT SUM(mark)\n" +
            "FROM result\n" +
            "WHERE username= :id ", nativeQuery = true)
    Object findSum(@Param("id") String id);

    @Query(value = "SELECT AVG (mark)\n" +
            "FROM result\n" +
            "WHERE username= :id ", nativeQuery = true)
    Object findAvg(@Param("id") String id);

    @Query(value = "SELECT * FROM result where id_exam= :idExam order by mark desc", nativeQuery = true)
    List<Result> findTopByExam(@Param("idExam") int idExam);

    List<Result> findByExamIdOrderByMarkDescEndTimeAsc(Integer examId);

    long countByExamId(Integer examId);

    @Query(value = "SELECT COUNT(*) FROM result WHERE id_exam = :examId AND username = :username", nativeQuery = true)
    long countAttemptsByExamAndUser(@Param("examId") int examId, @Param("username") String username);
}
