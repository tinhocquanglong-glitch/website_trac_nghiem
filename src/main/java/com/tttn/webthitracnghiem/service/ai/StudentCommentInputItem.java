package com.tttn.webthitracnghiem.service.ai;

import java.math.BigDecimal;

/**
 * Thông tin học sinh gửi từ bảng theo dõi lên AI để sinh nhận xét.
 */
public class StudentCommentInputItem {
    private Integer studentId;
    private String fullName;
    private String currentEvaluation; // "Tốt", "Khá", "Đạt", "Chưa đạt" (hoặc T, H, Đ, C)
    private BigDecimal regularScore1;
    private BigDecimal regularScore2;
    private BigDecimal midtermScore;
    private BigDecimal finalScore;
    private BigDecimal averageScore;
    private String currentComment;

    public StudentCommentInputItem() {}

    public StudentCommentInputItem(Integer studentId, String fullName, String currentEvaluation,
                                  BigDecimal regularScore1, BigDecimal regularScore2,
                                  BigDecimal midtermScore, BigDecimal finalScore,
                                  BigDecimal averageScore, String currentComment) {
        this.studentId = studentId;
        this.fullName = fullName;
        this.currentEvaluation = currentEvaluation;
        this.regularScore1 = regularScore1;
        this.regularScore2 = regularScore2;
        this.midtermScore = midtermScore;
        this.finalScore = finalScore;
        this.averageScore = averageScore;
        this.currentComment = currentComment;
    }

    public Integer getStudentId() { return studentId; }
    public void setStudentId(Integer studentId) { this.studentId = studentId; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getCurrentEvaluation() { return currentEvaluation; }
    public void setCurrentEvaluation(String currentEvaluation) { this.currentEvaluation = currentEvaluation; }

    public BigDecimal getRegularScore1() { return regularScore1; }
    public void setRegularScore1(BigDecimal regularScore1) { this.regularScore1 = regularScore1; }

    public BigDecimal getRegularScore2() { return regularScore2; }
    public void setRegularScore2(BigDecimal regularScore2) { this.regularScore2 = regularScore2; }

    public BigDecimal getMidtermScore() { return midtermScore; }
    public void setMidtermScore(BigDecimal midtermScore) { this.midtermScore = midtermScore; }

    public BigDecimal getFinalScore() { return finalScore; }
    public void setFinalScore(BigDecimal finalScore) { this.finalScore = finalScore; }

    public BigDecimal getAverageScore() { return averageScore; }
    public void setAverageScore(BigDecimal averageScore) { this.averageScore = averageScore; }

    public String getCurrentComment() { return currentComment; }
    public void setCurrentComment(String currentComment) { this.currentComment = currentComment; }
}
