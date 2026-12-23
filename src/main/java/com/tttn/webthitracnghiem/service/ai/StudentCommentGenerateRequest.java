package com.tttn.webthitracnghiem.service.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Yêu cầu sinh nhận xét học sinh bằng AI.
 */
public class StudentCommentGenerateRequest {
    private Integer classId;
    private String className;
    private Integer semester;
    private Integer month;
    private Integer subjectId;
    private String subjectName;
    private StudentAiCommentCategory category = StudentAiCommentCategory.SUBJECT;
    private String teacherNotes;
    private String fillMode = "EMPTY_ONLY"; // "EMPTY_ONLY" hoặc "OVERWRITE_ALL"
    private List<StudentCommentInputItem> students = new ArrayList<>();

    public StudentCommentGenerateRequest() {}

    public Integer getClassId() { return classId; }
    public void setClassId(Integer classId) { this.classId = classId; }

    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }

    public Integer getSemester() { return semester; }
    public void setSemester(Integer semester) { this.semester = semester; }

    public Integer getMonth() { return month; }
    public void setMonth(Integer month) { this.month = month; }

    public Integer getSubjectId() { return subjectId; }
    public void setSubjectId(Integer subjectId) { this.subjectId = subjectId; }

    public String getSubjectName() { return subjectName; }
    public void setSubjectName(String subjectName) { this.subjectName = subjectName; }

    public StudentAiCommentCategory getCategory() { return category; }
    public void setCategory(StudentAiCommentCategory category) { this.category = category; }

    public String getTeacherNotes() { return teacherNotes; }
    public void setTeacherNotes(String teacherNotes) { this.teacherNotes = teacherNotes; }

    public String getFillMode() { return fillMode; }
    public void setFillMode(String fillMode) { this.fillMode = fillMode; }

    public List<StudentCommentInputItem> getStudents() { return students; }
    public void setStudents(List<StudentCommentInputItem> students) { this.students = students; }
}
