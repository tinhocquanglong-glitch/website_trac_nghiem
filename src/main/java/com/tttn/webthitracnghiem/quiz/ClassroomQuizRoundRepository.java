package com.tttn.webthitracnghiem.quiz;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface ClassroomQuizRoundRepository extends JpaRepository<ClassroomQuizRound, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ClassroomQuizRound r where r.code = :code")
    Optional<ClassroomQuizRound> lock(@Param("code") String code);

    @Query("select r.code, r.title, r.mode, r.phase, r.openedAt from ClassroomQuizRound r where r.ownerId = :owner order by r.openedAt desc")
    List<Object[]> list(@Param("owner") String owner);
}
