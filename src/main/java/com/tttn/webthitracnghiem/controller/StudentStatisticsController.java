package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.ClassSubjectAssignment;
import com.tttn.webthitracnghiem.model.Result;
import com.tttn.webthitracnghiem.model.StudentMonthlyRecord;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.TrackedStudent;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.StudentMonthlyRecordRepository;
import com.tttn.webthitracnghiem.repository.SubjectRepository;
import com.tttn.webthitracnghiem.repository.TrackedStudentRepository;
import com.tttn.webthitracnghiem.service.IResultService;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.StudentTrackingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
public class StudentStatisticsController {
    @Autowired private IResultService resultService;
    @Autowired private IUserService userService;
    @Autowired(required = false) private TrackedStudentRepository trackedStudentRepository;
    @Autowired(required = false) private StudentMonthlyRecordRepository monthlyRecordRepository;
    @Autowired(required = false) private ClassSubjectAssignmentRepository assignmentRepository;
    @Autowired(required = false) private SubjectRepository subjectRepository;
    @Autowired(required = false) private StudentTrackingService trackingService;

    @GetMapping("/student/statistics")
    @Transactional(readOnly = true)
    public String statistics(
            @RequestParam(required = false) Integer semester,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false, defaultValue = "official") String tab,
            Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth == null ? null : auth.getName();
        User student = username == null ? null : userService.findById(username);

        int currentCalMonth = LocalDate.now().getMonthValue();
        int defaultSem = (currentCalMonth >= 9 || currentCalMonth == 1) ? 1 : 2;
        int selectedSemester = (semester != null && (semester == 1 || semester == 2)) ? semester : defaultSem;

        List<Integer> months = selectedSemester == 1 ? List.of(9, 10, 11, 12, 1) : List.of(2, 3, 4, 5);
        int defaultMonth = trackingService != null
                ? trackingService.defaultMonth(selectedSemester)
                : (selectedSemester == 1 ? 9 : 2);
        int selectedMonth = (month != null && months.contains(month)) ? month : defaultMonth;

        // 1. Tổng hợp bảng điểm chính thức theo môn từ Sổ theo dõi học sinh
        List<SubjectGradeRow> subjectGrades = new ArrayList<>();
        StudentMonthlyRecord homeroomRecord = null;
        StudentTrackingClass trackingClass = student != null ? student.getTrackingClass() : null;

        if (student != null && trackingClass != null && trackedStudentRepository != null && monthlyRecordRepository != null) {
            Map<Integer, SubjectGradeRow> rowMap = new LinkedHashMap<>();
            if (assignmentRepository != null) {
                List<ClassSubjectAssignment> assignments = assignmentRepository.findByTrackingClassId(trackingClass.getId());
                for (ClassSubjectAssignment asg : assignments) {
                    if (asg.getSubject() == null) continue;
                    SubjectGradeRow row = new SubjectGradeRow();
                    row.setSubjectId(asg.getSubject().getId());
                    row.setSubjectName(asg.getSubject().getName());
                    if (asg.getTeacher() != null) {
                        row.setAssignedTeacherId(asg.getTeacher().getId());
                        row.setTeacherName(asg.getTeacher().getFullName());
                    }
                    rowMap.put(asg.getSubject().getId(), row);
                }
            }

            String fullName = student.getFullName() != null ? student.getFullName().trim() : "";
            TrackedStudent trackedStudent = fullName.isEmpty() ? null
                    : trackedStudentRepository.findFirstByTrackingClassIdAndFullNameIgnoreCase(trackingClass.getId(), fullName).orElse(null);

            if (trackedStudent != null) {
                List<StudentMonthlyRecord> records = monthlyRecordRepository
                        .findByStudentIdAndSemesterAndMonth(trackedStudent.getId(), selectedSemester, selectedMonth);
                for (StudentMonthlyRecord rec : records) {
                    if (rec.getSubjectId() == null) {
                        if (rec.getTeacherId() == null) {
                            homeroomRecord = rec;
                        }
                        continue;
                    }
                    SubjectGradeRow row = rowMap.get(rec.getSubjectId());
                    if (row == null) {
                        row = new SubjectGradeRow();
                        row.setSubjectId(rec.getSubjectId());
                        String subjName = "Môn học #" + rec.getSubjectId();
                        if (subjectRepository != null) {
                            subjName = subjectRepository.findById(rec.getSubjectId())
                                    .map(Subject::getName)
                                    .orElse(subjName);
                        }
                        row.setSubjectName(subjName);
                        if (rec.getTeacherId() != null) {
                            User t = userService.findById(rec.getTeacherId());
                            row.setTeacherName(t != null ? t.getFullName() : rec.getTeacherId());
                        }
                        rowMap.put(rec.getSubjectId(), row);
                    }
                    boolean matchesAssignedTeacher = row.getAssignedTeacherId() == null
                            || Objects.equals(row.getAssignedTeacherId(), rec.getTeacherId());
                    if (matchesAssignedTeacher || !row.hasAnyScore()) {
                        row.mergeRecord(rec);
                    }
                }
            }
            subjectGrades.addAll(rowMap.values());
            subjectGrades.sort(Comparator.comparing(SubjectGradeRow::getSubjectName, String.CASE_INSENSITIVE_ORDER));
        }

        double overallSubjectAverage = subjectGrades.stream()
                .map(SubjectGradeRow::getAverageScore)
                .filter(Objects::nonNull)
                .mapToDouble(BigDecimal::doubleValue)
                .average()
                .orElse(0D);
        long scoredSubjectsCount = subjectGrades.stream().filter(SubjectGradeRow::hasAnyScore).count();

        // 2. Lấy lịch sử bài thi (Thi thật & Thi thử)
        List<Result> results = username == null ? List.of() : resultService.findByHistory(username);
        Comparator<Result> newestFirst = Comparator.comparing(Result::getEndTime,
                Comparator.nullsLast(Comparator.reverseOrder()));
        List<Result> realResults = results.stream()
                .filter(item -> item.getExam() != null && !item.getExam().isPractice())
                .sorted(newestFirst).collect(Collectors.toList());
        List<Result> practiceResults = results.stream()
                .filter(item -> item.getExam() != null && item.getExam().isPractice())
                .sorted(newestFirst).collect(Collectors.toList());

        Set<String> practiceSubjects = new LinkedHashSet<>();
        for (Result pr : practiceResults) {
            if (pr.getExam() != null && pr.getExam().getResolvedSubjectName() != null) {
                practiceSubjects.add(pr.getExam().getResolvedSubjectName());
            }
        }

        model.addAttribute("student", student);
        model.addAttribute("trackingClass", trackingClass);
        model.addAttribute("semester", selectedSemester);
        model.addAttribute("month", selectedMonth);
        model.addAttribute("months", months);
        model.addAttribute("activeTab", "practice".equalsIgnoreCase(tab) ? "practice" : "official");

        model.addAttribute("subjectGrades", subjectGrades);
        model.addAttribute("homeroomRecord", homeroomRecord);
        model.addAttribute("overallSubjectAverage", overallSubjectAverage);
        model.addAttribute("scoredSubjectsCount", scoredSubjectsCount);

        model.addAttribute("realResults", realResults);
        model.addAttribute("practiceResults", practiceResults);
        model.addAttribute("practiceSubjects", practiceSubjects);
        model.addAttribute("realAverage", average(realResults));
        model.addAttribute("practiceAverage", average(practiceResults));
        return "student/statistics";
    }

    private double average(List<Result> results) {
        return results.stream().mapToDouble(Result::getMark).average().orElse(0D);
    }

    public static class SubjectGradeRow {
        private Integer subjectId;
        private String subjectName;
        private String assignedTeacherId;
        private String teacherName;
        private BigDecimal regularScore1;
        private BigDecimal regularScore2;
        private BigDecimal midtermScore;
        private BigDecimal finalScore;
        private BigDecimal averageScore;
        private String resultEvaluation;
        private String progressComment;

        public void mergeRecord(StudentMonthlyRecord rec) {
            if (rec == null) return;
            if (rec.getRegularScore1() != null) this.regularScore1 = rec.getRegularScore1();
            if (rec.getRegularScore2() != null) this.regularScore2 = rec.getRegularScore2();
            if (rec.getMidtermScore() != null) this.midtermScore = rec.getMidtermScore();
            if (rec.getFinalScore() != null) this.finalScore = rec.getFinalScore();
            if (rec.getAverageScore() != null) this.averageScore = rec.getAverageScore();
            if (rec.getResultEvaluation() != null && !rec.getResultEvaluation().trim().isEmpty()) {
                this.resultEvaluation = rec.getResultEvaluation();
            }
            if (rec.getProgressComment() != null && !rec.getProgressComment().trim().isEmpty()) {
                this.progressComment = rec.getProgressComment();
            }
        }

        public boolean hasAnyScore() {
            return regularScore1 != null || regularScore2 != null || midtermScore != null
                    || finalScore != null || averageScore != null;
        }

        public Integer getSubjectId() { return subjectId; }
        public void setSubjectId(Integer subjectId) { this.subjectId = subjectId; }
        public String getSubjectName() { return subjectName; }
        public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
        public String getAssignedTeacherId() { return assignedTeacherId; }
        public void setAssignedTeacherId(String assignedTeacherId) { this.assignedTeacherId = assignedTeacherId; }
        public String getTeacherName() { return teacherName; }
        public void setTeacherName(String teacherName) { this.teacherName = teacherName; }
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
        public String getResultEvaluation() { return resultEvaluation; }
        public void setResultEvaluation(String resultEvaluation) { this.resultEvaluation = resultEvaluation; }
        public String getProgressComment() { return progressComment; }
        public void setProgressComment(String progressComment) { this.progressComment = progressComment; }
    }
}
