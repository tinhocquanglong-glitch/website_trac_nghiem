package com.tttn.webthitracnghiem.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;

import javax.persistence.*;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bài làm tự luận của học sinh cho một câu hỏi trong đề thi.
 */
@Entity
@Table(name = "student_essay_answer")
public class StudentEssayAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "result_id", referencedColumnName = "id", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @NotFound(action = NotFoundAction.IGNORE)
    @JsonBackReference
    private Result result;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", referencedColumnName = "id", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @NotFound(action = NotFoundAction.IGNORE)
    @JsonIgnore
    private Exam exam;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", referencedColumnName = "id", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @NotFound(action = NotFoundAction.IGNORE)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", referencedColumnName = "quesId", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @NotFound(action = NotFoundAction.IGNORE)
    private Question question;

    @Column(columnDefinition = "LONGTEXT")
    private String content; // Nội dung học sinh gõ trực tiếp (văn bản / công thức LaTeX)

    @Column(name = "image_urls", columnDefinition = "TEXT")
    private String imageUrls; // Danh sách link ảnh chụp bài làm (JSON array hoặc dấu phẩy)

    @Column(name = "score")
    private Double score; // Điểm số giáo viên chấm cho câu này

    @Column(name = "checked_rubrics", columnDefinition = "TEXT")
    private String checkedRubrics; // Danh sách các bước barem được tích chọn

    @Column(name = "teacher_feedback", columnDefinition = "TEXT")
    private String teacherFeedback; // Lời phê / nhận xét riêng cho câu này

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "graded_by", referencedColumnName = "id", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @NotFound(action = NotFoundAction.IGNORE)
    @JsonIgnore
    private User gradedBy;

    @Column(name = "graded_at")
    private Timestamp gradedAt;

    @Column(name = "status", length = 20)
    private String status = "SUBMITTED"; // SUBMITTED (Chờ chấm), GRADED (Đã chấm)

    public StudentEssayAnswer() {
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public Result getResult() { return result; }
    public void setResult(Result result) { this.result = result; }

    public Exam getExam() { return exam; }
    public void setExam(Exam exam) { this.exam = exam; }

    public User getStudent() { return student; }
    public void setStudent(User student) { this.student = student; }

    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getImageUrls() { return imageUrls; }
    public void setImageUrls(String imageUrls) { this.imageUrls = imageUrls; }

    public Double getScore() { return score; }
    public void setScore(Double score) { this.score = score; }

    public String getCheckedRubrics() { return checkedRubrics; }
    public void setCheckedRubrics(String checkedRubrics) { this.checkedRubrics = checkedRubrics; }

    public String getTeacherFeedback() { return teacherFeedback; }
    public void setTeacherFeedback(String teacherFeedback) { this.teacherFeedback = teacherFeedback; }

    public User getGradedBy() { return gradedBy; }
    public void setGradedBy(User gradedBy) { this.gradedBy = gradedBy; }

    public Timestamp getGradedAt() { return gradedAt; }
    public void setGradedAt(Timestamp gradedAt) { this.gradedAt = gradedAt; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public boolean isGraded() {
        return "GRADED".equalsIgnoreCase(status);
    }

    public List<String> getImageList() {
        if (imageUrls == null || imageUrls.trim().isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = imageUrls.split(",");
        List<String> list = new ArrayList<>();
        for (String p : parts) {
            String trimmed = p.trim();
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        return list;
    }

    public boolean hasImages() {
        return !getImageList().isEmpty();
    }
}
