package com.tttn.webthitracnghiem.model;

import java.util.ArrayList;
import java.util.List;

public class StudentImportExecutionResponse {
    private boolean success;
    private String message;
    private String className;
    private int totalProcessed;
    private int createdCount;
    private int skippedCount;
    private int errorCount;
    private List<StudentImportRow> createdStudents = new ArrayList<>();

    public StudentImportExecutionResponse() {
    }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }

    public int getTotalProcessed() { return totalProcessed; }
    public void setTotalProcessed(int totalProcessed) { this.totalProcessed = totalProcessed; }

    public int getCreatedCount() { return createdCount; }
    public void setCreatedCount(int createdCount) { this.createdCount = createdCount; }

    public int getSkippedCount() { return skippedCount; }
    public void setSkippedCount(int skippedCount) { this.skippedCount = skippedCount; }

    public int getErrorCount() { return errorCount; }
    public void setErrorCount(int errorCount) { this.errorCount = errorCount; }

    public List<StudentImportRow> getCreatedStudents() { return createdStudents; }
    public void setCreatedStudents(List<StudentImportRow> createdStudents) { this.createdStudents = createdStudents; }
}
