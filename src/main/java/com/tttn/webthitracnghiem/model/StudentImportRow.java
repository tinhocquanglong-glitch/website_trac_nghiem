package com.tttn.webthitracnghiem.model;

public class StudentImportRow {
    private int rowIndex;
    private int order;
    private String fullName;
    private String dob;
    private String gender;
    private String studentCode;
    private String phoneNumber;
    private String email;
    private String generatedUsername;
    private String generatedPassword;
    private String status; // READY, EXISTED, INVALID, CREATED
    private String message;

    public StudentImportRow() {
    }

    public int getRowIndex() { return rowIndex; }
    public void setRowIndex(int rowIndex) { this.rowIndex = rowIndex; }

    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getDob() { return dob; }
    public void setDob(String dob) { this.dob = dob; }

    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }

    public String getStudentCode() { return studentCode; }
    public void setStudentCode(String studentCode) { this.studentCode = studentCode; }

    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getGeneratedUsername() { return generatedUsername; }
    public void setGeneratedUsername(String generatedUsername) { this.generatedUsername = generatedUsername; }

    public String getGeneratedPassword() { return generatedPassword; }
    public void setGeneratedPassword(String generatedPassword) { this.generatedPassword = generatedPassword; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
