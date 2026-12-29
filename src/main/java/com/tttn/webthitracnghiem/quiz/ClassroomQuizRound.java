package com.tttn.webthitracnghiem.quiz;

import javax.persistence.*;

@Entity
@Table(name = "classroom_quiz_round", indexes = @Index(columnList = "owner_id"))
public class ClassroomQuizRound {
    @Id @Column(length = 8)
    String code;
    @Column(name = "owner_id", nullable = false, length = 191)
    String ownerId;
    @Column(nullable = false)
    Integer quizId;
    @Column(nullable = false)
    Integer schoolId;
    @Column(nullable = false, length = 160)
    String title;
    @Column(nullable = false, columnDefinition = "MEDIUMTEXT")
    String questions;
    @Column(name = "class_groups", nullable = false, columnDefinition = "TEXT")
    String groups;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12)
    QuizRules.Mode mode;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12)
    QuizRules.Phase phase;
    Integer questionSeconds;
    @Column(nullable = false)
    int currentIndex;
    @Column(nullable = false)
    long questionAt;
    @Column(nullable = false)
    long openedAt;

    int secondsPerQuestion() { return questionSeconds == null ? 10 : questionSeconds; }

    long questionDuration() { return secondsPerQuestion() * 1000L; }
}
