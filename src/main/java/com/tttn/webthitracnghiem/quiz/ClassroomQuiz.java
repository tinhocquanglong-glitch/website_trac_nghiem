package com.tttn.webthitracnghiem.quiz;

import javax.persistence.*;

@Entity
@Table(name = "classroom_quiz", indexes = @Index(columnList = "owner_id"))
public class ClassroomQuiz {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Integer id;
    @Column(name = "owner_id", nullable = false, length = 191)
    String ownerId;
    @Column(nullable = false)
    Integer schoolId;
    @Column(nullable = false)
    Integer subjectId;
    Integer gradeId;
    Integer questionSeconds;
    @Enumerated(EnumType.STRING) @Column(length = 12)
    QuizRules.Mode preferredMode;
    @Column(nullable = false, length = 160)
    String title;
    @Column(nullable = false, columnDefinition = "MEDIUMTEXT")
    String questions;
    @Column(nullable = false)
    int questionCount;
    @Column(nullable = false)
    long updatedAt;
}
