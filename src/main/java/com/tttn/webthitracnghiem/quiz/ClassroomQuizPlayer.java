package com.tttn.webthitracnghiem.quiz;

import javax.persistence.*;

@Entity
@Table(name = "classroom_quiz_player", uniqueConstraints = @UniqueConstraint(columnNames = {"round_code", "identity_key"}),
        indexes = @Index(columnList = "round_code"))
public class ClassroomQuizPlayer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "round_code", nullable = false)
    ClassroomQuizRound round;
    @Column(name = "identity_key", nullable = false, length = 195)
    String identity;
    @Column(nullable = false, length = 150)
    String displayName;
    @Column(nullable = false)
    Integer classId;
    @Column(nullable = false)
    boolean guest;
    @Column(nullable = false)
    int firstIndex;
    @Column(nullable = false)
    int currentIndex;
    @Column(nullable = false)
    long questionAt;
    @Column(nullable = false, columnDefinition = "TEXT")
    String answers = "[]";
}
