package com.tttn.webthitracnghiem.quiz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClassroomQuizPlayerRepository extends JpaRepository<ClassroomQuizPlayer, Long> {
    Optional<ClassroomQuizPlayer> findByRoundCodeAndIdentity(String code, String identity);
    List<ClassroomQuizPlayer> findByRoundCodeOrderById(String code);
    long countByRoundCode(String code);
}
