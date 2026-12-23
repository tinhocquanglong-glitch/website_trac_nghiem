package com.tttn.webthitracnghiem.model;

import java.util.ArrayList;
import java.util.List;

public class StudentImportPreviewResponse {
    private boolean success;
    private String message;
    private String className;
    private int totalRows;
    private int validCount;
    private int existingCount;
    private int invalidCount;
    private List<StudentImportRow> rows = new ArrayList<>();

    public StudentImportPreviewResponse() {
    }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }

    public int getTotalRows() { return totalRows; }
    public void setTotalRows(int totalRows) { this.totalRows = totalRows; }

    public int getValidCount() { return validCount; }
    public void setValidCount(int validCount) { this.validCount = validCount; }

    public int getExistingCount() { return existingCount; }
    public void setExistingCount(int existingCount) { this.existingCount = existingCount; }

    public int getInvalidCount() { return invalidCount; }
    public void setInvalidCount(int invalidCount) { this.invalidCount = invalidCount; }

    public List<StudentImportRow> getRows() { return rows; }
    public void setRows(List<StudentImportRow> rows) { this.rows = rows; }
}
