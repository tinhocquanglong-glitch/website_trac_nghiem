package com.tttn.webthitracnghiem.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tttn.webthitracnghiem.model.*;
import com.tttn.webthitracnghiem.repository.ExamRepository;
import com.tttn.webthitracnghiem.repository.QuestionRepository;
import com.tttn.webthitracnghiem.repository.ResultRepository;
import com.tttn.webthitracnghiem.repository.StudentEssayAnswerRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.service.IExamService;
import com.tttn.webthitracnghiem.service.ISubjectService;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.StudentTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.util.*;
import java.util.stream.Collectors;

@Controller
public class TeacherEssayGradingController {
    private static final Logger logger = LoggerFactory.getLogger(TeacherEssayGradingController.class);

    @Autowired private IExamService examService;
    @Autowired private IUserService userService;
    @Autowired private ResultRepository resultRepository;
    @Autowired private StudentEssayAnswerRepository essayAnswerRepository;
    @Autowired private QuestionRepository questionRepository;
    @Autowired(required = false) private StudentTrackingService trackingService;
    @Autowired(required = false) private ExamRepository examRepository;
    @Autowired(required = false) private StudentTrackingClassRepository trackingClassRepository;
    @Autowired(required = false) private ISubjectService subjectService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * DTO đại diện cho một thẻ đề thi trên Không gian Chấm bài & Khảo thí (Grading Hub).
     */
    public static class ExamGradingCardDto {
        private Exam exam;
        private long totalSubmissions;
        private long pendingCount;
        private long gradedCount;
        private int completionPercent;
        private String subjectName;
        private String scopeLabel;
        private Integer gradeNumber;
        private Integer classId;
        private String className;
        private boolean practice;
        private boolean hasEssay;
        private String scoreTypeBadge;
        private String scoreTypeLabel;

        public Exam getExam() { return exam; }
        public void setExam(Exam exam) { this.exam = exam; }
        public long getTotalSubmissions() { return totalSubmissions; }
        public void setTotalSubmissions(long totalSubmissions) { this.totalSubmissions = totalSubmissions; }
        public long getPendingCount() { return pendingCount; }
        public void setPendingCount(long pendingCount) { this.pendingCount = pendingCount; }
        public long getGradedCount() { return gradedCount; }
        public void setGradedCount(long gradedCount) { this.gradedCount = gradedCount; }
        public int getCompletionPercent() { return completionPercent; }
        public void setCompletionPercent(int completionPercent) { this.completionPercent = completionPercent; }
        public String getSubjectName() { return subjectName; }
        public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
        public String getScopeLabel() { return scopeLabel; }
        public void setScopeLabel(String scopeLabel) { this.scopeLabel = scopeLabel; }
        public Integer getGradeNumber() { return gradeNumber; }
        public void setGradeNumber(Integer gradeNumber) { this.gradeNumber = gradeNumber; }
        public Integer getClassId() { return classId; }
        public void setClassId(Integer classId) { this.classId = classId; }
        public String getClassName() { return className; }
        public void setClassName(String className) { this.className = className; }
        public boolean isPractice() { return practice; }
        public void setPractice(boolean practice) { this.practice = practice; }
        public boolean isHasEssay() { return hasEssay; }
        public void setHasEssay(boolean hasEssay) { this.hasEssay = hasEssay; }
        public String getScoreTypeBadge() { return scoreTypeBadge; }
        public void setScoreTypeBadge(String scoreTypeBadge) { this.scoreTypeBadge = scoreTypeBadge; }
        public String getScoreTypeLabel() { return scoreTypeLabel; }
        public void setScoreTypeLabel(String scoreTypeLabel) { this.scoreTypeLabel = scoreTypeLabel; }
    }

    /**
     * TRUNG TÂM CHẤM BÀI & KHẢO THÍ CỦA GIÁO VIÊN (Grading Hub).
     * Phân loại theo: Thi thật vs Thi thử, Cần chấm gấp, Khối, Lớp, Môn học.
     */
    @GetMapping("/teacher/grading")
    public String showGradingHub(
            @RequestParam(value = "tab", defaultValue = "official") String tab,
            @RequestParam(value = "grade", required = false) Integer grade,
            @RequestParam(value = "classId", required = false) Integer classId,
            @RequestParam(value = "subjectId", required = false) Integer subjectId,
            @RequestParam(value = "keyword", required = false) String keyword,
            Model model) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return "redirect:/login";
        }

        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));
        String username = auth.getName();
        User currentUser = userService.findById(username);

        // Lấy danh sách đề thi (nếu giáo viên: lấy đề thi của mình; nếu admin: lấy toàn bộ active)
        List<Exam> rawExams;
        if (isAdmin) {
            rawExams = examRepository != null ? examRepository.findAllActiveList() : List.of();
        } else {
            rawExams = examRepository != null ? examRepository.findActiveByUserId(username) : List.of();
        }

        // Lấy danh sách các lớp và môn học để đổ vào dropdown bộ lọc
        List<StudentTrackingClass> availableClasses = new ArrayList<>();
        if (trackingClassRepository != null) {
            if (currentUser != null && currentUser.getSchool() != null) {
                availableClasses = trackingClassRepository.findBySchoolIdOrderBySchoolYearDescClassNameAsc(currentUser.getSchool().getId());
            } else {
                availableClasses = trackingClassRepository.findAllByOrderBySchoolYearDescClassNameAsc();
            }
        }

        List<Subject> availableSubjects = new ArrayList<>();
        if (subjectService != null) {
            subjectService.findAll().forEach(availableSubjects::add);
        }

        // Tạo danh sách Khối (1..12) từ classes & exams
        Set<Integer> availableGrades = new TreeSet<>();
        for (StudentTrackingClass c : availableClasses) {
            if (c.getGrade() != null) availableGrades.add(c.getGrade());
        }
        for (Exam e : rawExams) {
            if (e.getTargetGrade() != null) availableGrades.add(e.getTargetGrade());
            else if (e.getGradeLevel() != null) availableGrades.add(e.getGradeLevel());
        }
        if (availableGrades.isEmpty()) {
            availableGrades.addAll(List.of(1, 2, 3, 4, 5));
        }

        // Chuẩn bị DTO cho từng đề thi và tính toán số liệu thống kê chấm bài
        List<ExamGradingCardDto> allCardDtos = new ArrayList<>();
        long totalPendingSubmissions = 0;
        long totalOfficialExams = 0;
        long totalPracticeExams = 0;
        long totalUrgentExams = 0;

        for (Exam exam : rawExams) {
            ExamGradingCardDto dto = new ExamGradingCardDto();
            dto.setExam(exam);
            dto.setPractice(exam.isPractice());
            dto.setHasEssay(exam.hasEssay());

            // Tên môn học
            String subName = "Chung";
            if (exam.getSubject() != null && exam.getSubject().getName() != null) {
                subName = exam.getSubject().getName();
            } else if (exam.getLessonPlanLesson() != null && exam.getLessonPlanLesson().getChapter() != null
                    && exam.getLessonPlanLesson().getChapter().getLessonPlan() != null
                    && exam.getLessonPlanLesson().getChapter().getLessonPlan().getSubject() != null) {
                subName = exam.getLessonPlanLesson().getChapter().getLessonPlan().getSubject().getName();
            } else if (exam.getLesson() != null && exam.getLesson().getChapter() != null
                    && exam.getLesson().getChapter().getSubjectClasses() != null
                    && exam.getLesson().getChapter().getSubjectClasses().getSubject() != null) {
                subName = exam.getLesson().getChapter().getSubjectClasses().getSubject().getName();
            }
            dto.setSubjectName(subName);

            // Xác định Khối và Lớp
            Integer gradeNum = null;
            Integer cId = null;
            String cName = null;
            String scopeLabel = "Toàn trường";

            if (exam.getTargetClass() != null) {
                cId = exam.getTargetClass().getId();
                cName = exam.getTargetClass().getClassName();
                gradeNum = exam.getTargetClass().getGrade() != null ? exam.getTargetClass().getGrade() : exam.getTargetGrade();
                scopeLabel = "Lớp " + cName;
            } else if (exam.getTargetGrade() != null) {
                gradeNum = exam.getTargetGrade();
                scopeLabel = "Khối " + gradeNum;
            } else if (exam.getGradeLevel() != null) {
                gradeNum = exam.getGradeLevel();
                scopeLabel = "Khối " + gradeNum;
            }
            dto.setGradeNumber(gradeNum);
            dto.setClassId(cId);
            dto.setClassName(cName);
            dto.setScopeLabel(scopeLabel);

            // Phân loại điểm số & badge
            if (exam.isPractice()) {
                dto.setScoreTypeLabel("Thi thử / Luyện tập");
                dto.setScoreTypeBadge("badge-practice");
                totalPracticeExams++;
            } else {
                totalOfficialExams++;
                String st = exam.getScoreType();
                if ("REGULAR_1".equalsIgnoreCase(st)) {
                    dto.setScoreTypeLabel("ĐGTX 1 (Thường xuyên 1)");
                    dto.setScoreTypeBadge("badge-official-regular");
                } else if ("REGULAR_2".equalsIgnoreCase(st)) {
                    dto.setScoreTypeLabel("ĐGTX 2 (Thường xuyên 2)");
                    dto.setScoreTypeBadge("badge-official-regular");
                } else if ("MIDTERM".equalsIgnoreCase(st)) {
                    dto.setScoreTypeLabel("Giữa kỳ");
                    dto.setScoreTypeBadge("badge-official-term");
                } else if ("FINAL".equalsIgnoreCase(st)) {
                    dto.setScoreTypeLabel("Cuối kỳ");
                    dto.setScoreTypeBadge("badge-official-term");
                } else {
                    dto.setScoreTypeLabel("Chính thức / Đánh giá");
                    dto.setScoreTypeBadge("badge-official-generic");
                }
            }

            // Tính số bài nộp & tiến độ chấm
            List<Result> results = resultRepository.findByExamIdOrderByMarkDescEndTimeAsc(exam.getId());
            long totalSubs = results.size();
            long pendingSubs = results.stream().filter(Result::isPendingEssay).count();
            long gradedSubs = results.stream().filter(r -> "GRADED".equalsIgnoreCase(r.getGradingStatus())).count();
            int percent = totalSubs > 0 ? (int) Math.round((double) gradedSubs / totalSubs * 100) : 0;

            dto.setTotalSubmissions(totalSubs);
            dto.setPendingCount(pendingSubs);
            dto.setGradedCount(gradedSubs);
            dto.setCompletionPercent(percent);

            if (pendingSubs > 0) {
                totalPendingSubmissions += pendingSubs;
                totalUrgentExams++;
            }

            allCardDtos.add(dto);
        }

        // Lọc danh sách theo Tab và Filter Toolbar
        List<ExamGradingCardDto> filteredList = allCardDtos.stream()
                .filter(dto -> {
                    if (keyword != null && !keyword.trim().isEmpty()) {
                        String kw = keyword.trim().toLowerCase();
                        boolean matchName = dto.getExam().getNameExam() != null && dto.getExam().getNameExam().toLowerCase().contains(kw);
                        boolean matchCode = dto.getExam().getIdName() != null && dto.getExam().getIdName().toLowerCase().contains(kw);
                        if (!matchName && !matchCode) return false;
                    }
                    if (grade != null && !grade.equals(0)) {
                        if (dto.getGradeNumber() == null || !dto.getGradeNumber().equals(grade)) return false;
                    }
                    if (classId != null && !classId.equals(0)) {
                        if (dto.getClassId() == null || !dto.getClassId().equals(classId)) return false;
                    }
                    if (subjectId != null && !subjectId.equals(0)) {
                        Exam e = dto.getExam();
                        boolean matchSub = (e.getSubject() != null && e.getSubject().getId() == subjectId);
                        if (!matchSub) return false;
                    }

                    // Lọc theo Tab
                    if ("official".equalsIgnoreCase(tab)) {
                        return !dto.isPractice();
                    } else if ("practice".equalsIgnoreCase(tab)) {
                        return dto.isPractice();
                    } else if ("pending".equalsIgnoreCase(tab)) {
                        return dto.getPendingCount() > 0;
                    }
                    return true; // "all"
                })
                .collect(Collectors.toList());

        model.addAttribute("exams", filteredList);
        model.addAttribute("activeTab", tab);
        model.addAttribute("selectedGrade", grade);
        model.addAttribute("selectedClassId", classId);
        model.addAttribute("selectedSubjectId", subjectId);
        model.addAttribute("keyword", keyword);

        model.addAttribute("grades", availableGrades);
        model.addAttribute("classes", availableClasses);
        model.addAttribute("subjects", availableSubjects);

        model.addAttribute("totalPendingSubmissions", totalPendingSubmissions);
        model.addAttribute("totalOfficialExams", totalOfficialExams);
        model.addAttribute("totalPracticeExams", totalPracticeExams);
        model.addAttribute("totalUrgentExams", totalUrgentExams);
        model.addAttribute("totalExamsCount", rawExams.size());
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("isAdmin", isAdmin);

        return "teacher/grading-hub";
    }

    /**
     * Danh sách tất cả bài nộp của một đề thi cần chấm tự luận.
     */
    @GetMapping("/teacher/exams/{examId}/essay-grading")
    public String listSubmissionsToGrade(@PathVariable Integer examId, Model model) {
        Exam exam = examService.findById(examId);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (exam == null || !canGrade(exam, auth)) {
            return "redirect:/teacher/grading";
        }

        List<Result> results = resultRepository.findByExamIdOrderByMarkDescEndTimeAsc(examId);

        // Đếm số bài đã nộp, số bài đang chờ chấm tự luận, số bài đã chấm
        long pendingCount = results.stream().filter(Result::isPendingEssay).count();
        long gradedCount = results.stream().filter(r -> "GRADED".equalsIgnoreCase(r.getGradingStatus())).count();

        // Thu thập danh sách lớp của các học sinh nộp bài để hỗ trợ Tab phân chia theo lớp
        Map<Integer, String> resultClassNameMap = new HashMap<>();
        Set<String> classList = new TreeSet<>();
        for (Result r : results) {
            String cName = "Chưa xếp lớp";
            if (r.getUsers() != null && r.getUsers().getTrackingClass() != null && r.getUsers().getTrackingClass().getClassName() != null) {
                cName = r.getUsers().getTrackingClass().getClassName();
            }
            resultClassNameMap.put(r.getId(), cName);
            classList.add(cName);
        }

        model.addAttribute("exam", exam);
        model.addAttribute("results", results);
        model.addAttribute("resultClassNameMap", resultClassNameMap);
        model.addAttribute("classList", classList);
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("gradedCount", gradedCount);
        model.addAttribute("totalCount", results.size());
        return "teacher/essay-grading-list";
    }

    /**
     * Màn hình Workspace chấm bài tự luận của 1 học sinh (Split-Screen).
     */
    @GetMapping("/teacher/grading/{resultId}")
    public String showGradingWorkspace(@PathVariable Integer resultId, Model model) {
        Result result = resultRepository.findById(resultId).orElse(null);
        if (result == null) {
            return "redirect:/exam/list";
        }
        Exam exam = result.getExam();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (exam == null || !canGrade(exam, auth)) {
            return "redirect:/exam/list";
        }

        // Lấy danh sách các câu trả lời tự luận của bài thi này
        List<StudentEssayAnswer> essayAnswers = essayAnswerRepository.findByResultIdOrderByIdAsc(resultId);

        // Sắp xếp câu trả lời theo thứ tự câu hỏi trong đề
        Map<Integer, Integer> questionOrderMap = new HashMap<>();
        if (exam.getQuestions() != null) {
            for (int i = 0; i < exam.getQuestions().size(); i++) {
                questionOrderMap.put(exam.getQuestions().get(i).getQuesId(), i + 1);
            }
        }
        essayAnswers.sort(Comparator.comparingInt(a -> questionOrderMap.getOrDefault(a.getQuestion().getQuesId(), 999)));

        // Tìm bài nộp tiếp theo đang chờ chấm (để hỗ trợ nút [Lưu & Chấm bài tiếp theo])
        List<Result> allSubmissions = resultRepository.findByExamIdOrderByMarkDescEndTimeAsc(exam.getId());
        Integer nextResultId = null;
        Integer prevResultId = null;
        for (int i = 0; i < allSubmissions.size(); i++) {
            if (allSubmissions.get(i).getId() == resultId) {
                if (i > 0) prevResultId = allSubmissions.get(i - 1).getId();
                // Tìm bài nộp kế tiếp (ưu tiên bài PENDING_ESSAY)
                for (int j = i + 1; j < allSubmissions.size(); j++) {
                    if (allSubmissions.get(j).isPendingEssay()) {
                        nextResultId = allSubmissions.get(j).getId();
                        break;
                    }
                }
                if (nextResultId == null && i + 1 < allSubmissions.size()) {
                    nextResultId = allSubmissions.get(i + 1).getId();
                }
                break;
            }
        }

        // Xử lý bài làm trắc nghiệm của học sinh
        List<Map<String, Object>> mcqGradingList = new ArrayList<>();
        int mcqCorrectCount = 0;
        int mcqWrongCount = 0;
        int mcqUnansweredCount = 0;
        double pointsPerMcq = 0.0;

        // Tạo map question theo ID từ đề thi
        Map<Integer, Question> examQuestionsMap = new HashMap<>();
        if (exam.getQuestions() != null) {
            for (Question q : exam.getQuestions()) {
                examQuestionsMap.put(q.getQuesId(), q);
            }
        }

        String mcqJson = result.getMcqAnswersJson();
        if (mcqJson != null && !mcqJson.trim().isEmpty()) {
            try {
                List<Map<String, Object>> rawMcqList = objectMapper.readValue(
                        mcqJson, new TypeReference<List<Map<String, Object>>>() {});
                for (Map<String, Object> rawItem : rawMcqList) {
                    Integer qId = (Integer) rawItem.get("quesId");
                    Question q = examQuestionsMap.get(qId);
                    if (q == null && qId != null && questionRepository != null) {
                        q = questionRepository.findById(qId).orElse(null);
                    }
                    if (q != null) {
                        Map<String, Object> viewItem = new LinkedHashMap<>(rawItem);
                        viewItem.put("title", q.getTitle());
                        viewItem.put("optionA", q.getOptionA());
                        viewItem.put("optionB", q.getOptionB());
                        viewItem.put("optionC", q.getOptionC());
                        viewItem.put("optionD", q.getOptionD());
                        viewItem.put("level", q.getLevel());

                        Boolean isCorrect = (Boolean) rawItem.get("isCorrect");
                        Number chosenNum = (Number) rawItem.get("chosen");
                        int chosenVal = chosenNum != null ? chosenNum.intValue() : 0;
                        if (Boolean.TRUE.equals(isCorrect)) {
                            mcqCorrectCount++;
                        } else if (chosenVal > 0) {
                            mcqWrongCount++;
                        } else {
                            mcqUnansweredCount++;
                        }
                        if (rawItem.get("maxPoint") instanceof Number) {
                            pointsPerMcq = ((Number) rawItem.get("maxPoint")).doubleValue();
                        }
                        mcqGradingList.add(viewItem);
                    }
                }
            } catch (Exception e) {
                logger.warn("Không thể parse mcqAnswersJson cho result {}: {}", resultId, e.getMessage());
            }
        } else {
            // Fallback nếu chưa có mcq_answers_json: hiển thị danh sách câu trắc nghiệm của đề thi
            if (exam.getQuestions() != null) {
                int ord = 0;
                for (Question q : exam.getQuestions()) {
                    if (q.isMultipleChoice() || q.getQuestionType() == null || q.getQuestionType().isEmpty()) {
                        ord++;
                        Map<String, Object> viewItem = new LinkedHashMap<>();
                        viewItem.put("quesId", q.getQuesId());
                        viewItem.put("order", ord);
                        viewItem.put("title", q.getTitle());
                        viewItem.put("optionA", q.getOptionA());
                        viewItem.put("optionB", q.getOptionB());
                        viewItem.put("optionC", q.getOptionC());
                        viewItem.put("optionD", q.getOptionD());
                        viewItem.put("level", q.getLevel());
                        viewItem.put("chosen", 0);
                        viewItem.put("correct", q.getAns());
                        viewItem.put("isCorrect", false);
                        viewItem.put("pointEarned", 0.0);
                        viewItem.put("maxPoint", 0.0);
                        mcqGradingList.add(viewItem);
                    }
                }
            }
        }

        model.addAttribute("result", result);
        model.addAttribute("exam", exam);
        model.addAttribute("essayAnswers", essayAnswers);
        model.addAttribute("mcqGradingList", mcqGradingList);
        model.addAttribute("mcqCorrectCount", mcqCorrectCount);
        model.addAttribute("mcqWrongCount", mcqWrongCount);
        model.addAttribute("mcqUnansweredCount", mcqUnansweredCount);
        model.addAttribute("pointsPerMcq", pointsPerMcq);
        model.addAttribute("nextResultId", nextResultId);
        model.addAttribute("prevResultId", prevResultId);
        return "teacher/gradeEssay";
    }

    /**
     * DTO nhận dữ liệu lưu điểm chấm bài tự luận.
     */
    public static class SaveGradingRequest {
        private String generalFeedback;
        private List<AnswerGradeItem> answers;

        public String getGeneralFeedback() { return generalFeedback; }
        public void setGeneralFeedback(String generalFeedback) { this.generalFeedback = generalFeedback; }
        public List<AnswerGradeItem> getAnswers() { return answers; }
        public void setAnswers(List<AnswerGradeItem> answers) { this.answers = answers; }

        public static class AnswerGradeItem {
            private Integer answerId;
            private Double score;
            private List<Integer> checkedRubrics;
            private String feedback;

            public Integer getAnswerId() { return answerId; }
            public void setAnswerId(Integer answerId) { this.answerId = answerId; }
            public Double getScore() { return score; }
            public void setScore(Double score) { this.score = score; }
            public List<Integer> getCheckedRubrics() { return checkedRubrics; }
            public void setCheckedRubrics(List<Integer> checkedRubrics) { this.checkedRubrics = checkedRubrics; }
            public String getFeedback() { return feedback; }
            public void setFeedback(String feedback) { this.feedback = feedback; }
        }
    }

    /**
     * API Lưu điểm chấm bài tự luận, tổng hợp điểm 10 và đồng bộ vào Sổ theo dõi nề nếp.
     */
    @PostMapping("/teacher/grading/{resultId}/save")
    @ResponseBody
    @Transactional
    public ResponseEntity<?> saveGrading(@PathVariable Integer resultId,
                                        @RequestBody SaveGradingRequest request) {
        try {
            Result result = resultRepository.findForGrading(resultId).orElse(null);
            if (result == null) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Không tìm thấy bài thi."));
            }
            Exam exam = result.getExam();
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (exam == null || !canGrade(exam, auth)) {
                return ResponseEntity.status(403).body(Map.of("success", false, "message", "Bạn không có quyền chấm bài thi này."));
            }

            User teacher = userService.findById(auth.getName());
            Timestamp now = new Timestamp(System.currentTimeMillis());

            double totalEssayScore = 0.0;

            if (request.getAnswers() != null) {
                for (SaveGradingRequest.AnswerGradeItem item : request.getAnswers()) {
                    if (item.getAnswerId() == null) continue;
                    StudentEssayAnswer answer = essayAnswerRepository.findById(item.getAnswerId()).orElse(null);
                    if (answer != null) {
                        double itemScore = item.getScore() != null ? Math.max(0.0, item.getScore()) : 0.0;
                        // Điểm câu không được vượt quá maxScore của câu theo đề thi này
                        double qMax = exam != null && answer.getQuestion() != null
                                ? exam.getQuestionMaxScore(answer.getQuestion())
                                : (answer.getQuestion() != null && answer.getQuestion().getMaxScore() != null ? answer.getQuestion().getMaxScore() : 1.0);
                        itemScore = Math.min(itemScore, qMax);
                        itemScore = Math.round(itemScore * 100.0) / 100.0;

                        answer.setScore(itemScore);
                        answer.setTeacherFeedback(item.getFeedback() != null ? item.getFeedback().trim() : "");
                        if (item.getCheckedRubrics() != null) {
                            answer.setCheckedRubrics(objectMapper.writeValueAsString(item.getCheckedRubrics()));
                        }
                        answer.setStatus("GRADED");
                        answer.setGradedBy(teacher);
                        answer.setGradedAt(now);
                        essayAnswerRepository.save(answer);

                        totalEssayScore += itemScore;
                    }
                }
            }

            totalEssayScore = Math.round(totalEssayScore * 100.0) / 100.0;

            // FIX #2: Kiểm tra tổng điểm essay không vượt quá phần dành cho tự luận
            double expectedEssayMax = exam.getTotalEssayMaxScore();
            String scoreWarning = null;
            if (expectedEssayMax > 0 && totalEssayScore > expectedEssayMax + 0.001) {
                scoreWarning = String.format(
                    "Tổng điểm tự luận chấm (%.1f đ) vượt quá giới hạn phần tự luận (%.1f đ). Hệ thống đã tự động giới hạn về %.1f đ.",
                    totalEssayScore, expectedEssayMax, expectedEssayMax);
                totalEssayScore = expectedEssayMax;
                totalEssayScore = Math.round(totalEssayScore * 100.0) / 100.0;
            }

            result.setEssayMark(totalEssayScore);

            double mcqMark = result.getMcqMark() != null ? result.getMcqMark() : 0.0;
            // FIX #2: Tính finalMark theo đúng logic: mcqMark + essayMark (đã được clamp về giới hạn)
            // Không cần Math.min(10.0,...) vì đã validate ở tầng tạo đề (Fix #1)
            // Nhưng giữ lại như lưới chống đỡ cuối cùng và log nếu xảy ra
            double rawFinalMark = mcqMark + totalEssayScore;
            if (rawFinalMark > 10.0 + 0.001) {
                logger.warn("finalMark ({}) > 10 for resultId={}, mcqMark={}, essayMark={}. Clamping to 10.",
                        rawFinalMark, resultId, mcqMark, totalEssayScore);
                rawFinalMark = 10.0;
            }
            double finalMark = Math.round(rawFinalMark * 100.0) / 100.0;

            result.setMark(finalMark);
            result.setGradingStatus("GRADED");
            result.setGradedBy(teacher);
            result.setGradedAt(now);
            if (request.getGeneralFeedback() != null) {
                result.setGeneralFeedback(request.getGeneralFeedback().trim());
            }
            var tracking = trackingService == null ? null : trackingService.recordEssayScore(result);
            resultRepository.save(result);

            // Tìm bài nộp tiếp theo đang chờ chấm
            List<Result> allSubmissions = resultRepository.findByExamIdOrderByMarkDescEndTimeAsc(exam.getId());
            Integer nextResultId = null;
            for (Result r : allSubmissions) {
                if (r.getId() != resultId && r.isPendingEssay()) {
                    nextResultId = r.getId();
                    break;
                }
            }

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "finalMark", finalMark,
                    "essayMark", totalEssayScore,
                    "nextResultId", nextResultId != null ? nextResultId : 0,
                    "message", "Đã lưu kết quả chấm bài thành công!",
                    "scoreWarning", scoreWarning != null ? scoreWarning : "",
                    "trackingMonth", tracking == null || tracking.month() == null ? 0 : tracking.month(),
                    "trackingWarning", tracking == null ? "" : tracking.warning()
            ));
        } catch (Exception ex) {
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            }
            logger.error("Error saving essay grading: ", ex);
            return ResponseEntity.status(500).body(Map.of("success", false, "message", "Chưa lưu được kết quả chấm bài. Vui lòng thử lại."));
        }
    }

    private boolean canGrade(Exam exam, Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) return false;
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"))) {
            return true;
        }
        User current = userService.findById(auth.getName());
        return current != null && exam.getUsers() != null && current.getId().equals(exam.getUsers().getId());
    }
}
