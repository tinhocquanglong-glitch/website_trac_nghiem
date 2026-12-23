package com.tttn.webthitracnghiem.model;

/**
 * Tiêu chí chấm điểm trong Barem của câu hỏi Tự luận.
 */
public class QuestionRubricItem {
    private int step;
    private String description;
    private double points;

    public QuestionRubricItem() {
    }

    public QuestionRubricItem(int step, String description, double points) {
        this.step = step;
        this.description = description;
        this.points = points;
    }

    public int getStep() { return step; }
    public void setStep(int step) { this.step = step; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public double getPoints() { return points; }
    public void setPoints(double points) { this.points = points; }
}
