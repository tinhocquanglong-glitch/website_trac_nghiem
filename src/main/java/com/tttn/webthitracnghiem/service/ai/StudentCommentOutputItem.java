package com.tttn.webthitracnghiem.service.ai;

/**
 * Kết quả nhận xét học sinh do AI sinh ra.
 */
public class StudentCommentOutputItem {
    private Integer studentId;
    private String fullName;
    private String evaluation; // "Tốt", "Khá", "Đạt", "Chưa đạt"
    private String comment;

    public StudentCommentOutputItem() {}

    public StudentCommentOutputItem(Integer studentId, String fullName, String evaluation, String comment) {
        this.studentId = studentId;
        this.fullName = fullName;
        this.evaluation = evaluation;
        this.comment = comment;
    }

    public Integer getStudentId() { return studentId; }
    public void setStudentId(Integer studentId) { this.studentId = studentId; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEvaluation() { return evaluation; }
    public void setEvaluation(String evaluation) { this.evaluation = evaluation; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
}
