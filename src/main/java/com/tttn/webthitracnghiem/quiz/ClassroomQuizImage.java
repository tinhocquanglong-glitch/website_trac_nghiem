package com.tttn.webthitracnghiem.quiz;

import javax.persistence.*;

@Entity
@Table(name = "classroom_quiz_image")
public class ClassroomQuizImage {
    @Id @Column(length = 64)
    String id;
    @Column(nullable = false, columnDefinition = "MEDIUMTEXT")
    String dataUrl;
}
