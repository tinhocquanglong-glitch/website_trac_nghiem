package com.tttn.webthitracnghiem.model;
import org.hibernate.annotations.NotFoundAction;
import org.hibernate.annotations.NotFound;

import com.fasterxml.jackson.annotation.JsonBackReference;
import org.springframework.stereotype.Component;

import javax.persistence.*;
import java.sql.Timestamp;

@Component
@Entity
public class Result {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;
    private double mark;
    private Timestamp startTime;
    private Timestamp endTime;

    @ManyToOne(targetEntity = User.class, fetch = FetchType.LAZY)
    @JoinColumn(name = "username",referencedColumnName = "id" )
    @NotFound(action = NotFoundAction.IGNORE)
    @JsonBackReference
    private User users;


    @ManyToOne(targetEntity = Exam.class, fetch = FetchType.LAZY)
    @JoinColumn(name = "id_exam",referencedColumnName = "id")
    @NotFound(action = NotFoundAction.IGNORE)
    @JsonBackReference
    private Exam exam;

    @Column(name = "score_month")
    private Integer scoreMonth;

    @Column(name = "essay_mark")
    private Double essayMark;

    @Column(name = "mcq_mark")
    private Double mcqMark;

    @Column(name = "grading_status", length = 20)
    private String gradingStatus; // "GRADED", "PENDING_ESSAY"

    @Column(name = "graded_at")
    private Timestamp gradedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "graded_by", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @NotFound(action = NotFoundAction.IGNORE)
    private User gradedBy;

    @Column(name = "general_feedback", columnDefinition = "text")
    private String generalFeedback;

    @Column(name = "mcq_answers_json", columnDefinition = "longtext")
    private String mcqAnswersJson;

    public Result() {
    }

    public Result(int id, double mark, Timestamp startTime, Timestamp endTime, User users, Exam exam) {
        this.id = id;
        this.mark = mark;
        this.startTime = startTime;
        this.endTime = endTime;
        this.users = users;
        this.exam = exam;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public User getUsers() {
        return users;
    }

    public void setUsers(User users) {
        this.users = users;
    }

    public Exam getExam() {
        return exam;
    }

    public void setExam(Exam exam) {
        this.exam = exam;
    }

    public Timestamp getStartTime() {
        return startTime;
    }

    public void setStartTime(Timestamp startTime) {
        this.startTime = startTime;
    }

    public Timestamp getEndTime() {
        return endTime;
    }

    public void setEndTime(Timestamp endTime) {
        this.endTime = endTime;
    }

    public double getMark() {
        return mark;
    }

    public void setMark(double mark) {
        this.mark = mark;
    }

    public Integer getScoreMonth() { return scoreMonth; }
    public void setScoreMonth(Integer scoreMonth) { this.scoreMonth = scoreMonth; }

    public Double getEssayMark() { return essayMark; }
    public void setEssayMark(Double essayMark) { this.essayMark = essayMark; }

    public Double getMcqMark() { return mcqMark; }
    public void setMcqMark(Double mcqMark) { this.mcqMark = mcqMark; }

    public String getGradingStatus() {
        return gradingStatus != null ? gradingStatus : "GRADED";
    }
    public void setGradingStatus(String gradingStatus) { this.gradingStatus = gradingStatus; }

    public boolean isPendingEssay() {
        return "PENDING_ESSAY".equalsIgnoreCase(this.gradingStatus);
    }

    public Timestamp getGradedAt() { return gradedAt; }
    public void setGradedAt(Timestamp gradedAt) { this.gradedAt = gradedAt; }

    public User getGradedBy() { return gradedBy; }
    public void setGradedBy(User gradedBy) { this.gradedBy = gradedBy; }

    public String getGeneralFeedback() { return generalFeedback; }
    public void setGeneralFeedback(String generalFeedback) { this.generalFeedback = generalFeedback; }

    public String getMcqAnswersJson() { return mcqAnswersJson; }
    public void setMcqAnswersJson(String mcqAnswersJson) { this.mcqAnswersJson = mcqAnswersJson; }
}
