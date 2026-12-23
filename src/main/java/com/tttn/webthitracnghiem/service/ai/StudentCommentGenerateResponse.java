package com.tttn.webthitracnghiem.service.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Phản hồi kết quả sinh nhận xét học sinh từ API backend.
 */
public class StudentCommentGenerateResponse {
    private boolean success;
    private String message;
    private String modelUsed;
    private List<StudentCommentOutputItem> comments = new ArrayList<>();

    public StudentCommentGenerateResponse() {}

    public StudentCommentGenerateResponse(boolean success, String message, List<StudentCommentOutputItem> comments) {
        this.success = success;
        this.message = message;
        this.comments = comments != null ? comments : new ArrayList<>();
    }

    public static StudentCommentGenerateResponse ok(String message, List<StudentCommentOutputItem> comments, String modelUsed) {
        StudentCommentGenerateResponse res = new StudentCommentGenerateResponse(true, message, comments);
        res.setModelUsed(modelUsed);
        return res;
    }

    public static StudentCommentGenerateResponse fail(String message) {
        return new StudentCommentGenerateResponse(false, message, new ArrayList<>());
    }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getModelUsed() { return modelUsed; }
    public void setModelUsed(String modelUsed) { this.modelUsed = modelUsed; }

    public List<StudentCommentOutputItem> getComments() { return comments; }
    public void setComments(List<StudentCommentOutputItem> comments) { this.comments = comments; }
}
