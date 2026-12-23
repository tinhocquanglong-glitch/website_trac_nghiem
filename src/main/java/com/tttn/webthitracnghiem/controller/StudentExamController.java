package com.tttn.webthitracnghiem.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.model.Question;
import com.tttn.webthitracnghiem.model.Result;
import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.model.StudentEssayAnswer;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.QuestionRepository;
import com.tttn.webthitracnghiem.repository.ResultRepository;
import com.tttn.webthitracnghiem.repository.StudentEssayAnswerRepository;
import com.tttn.webthitracnghiem.service.IExamService;
import com.tttn.webthitracnghiem.service.IResultService;
import com.tttn.webthitracnghiem.service.IUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
public class StudentExamController {
    @Autowired
    private IExamService examService;

    @Autowired
    private IResultService resultService;

    @Autowired
    private IUserService userService;

    @Autowired
    private ResultRepository resultRepository;

    @Autowired
    private StudentEssayAnswerRepository essayAnswerRepository;

    @Autowired
    private QuestionRepository questionRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @GetMapping("/student/exams")
    public String list(Model model) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            return "redirect:/login";
        }

        User student = userService.findById(authentication.getName());
        List<Exam> assignedExams = student == null ? List.of() : examService.getAll().stream()
                .filter(Objects::nonNull)
                .filter(exam -> !exam.isPractice())
                .filter(exam -> canTake(exam, student))
                .sorted(Comparator.comparing(Exam::getStartTime,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        Map<Integer, Result> completedResults = new LinkedHashMap<>();
        Map<Integer, Long> attemptCounts = new LinkedHashMap<>();
        if (student != null && resultService != null) {
            List<Result> results = resultService.findByHistory(student.getId());
            if (results != null) {
                results.stream()
                        .filter(Objects::nonNull)
                        .filter(result -> result.getExam() != null)
                        .forEach(result -> {
                            int examId = result.getExam().getId();
                            completedResults.put(examId, result);
                            attemptCounts.put(examId, attemptCounts.getOrDefault(examId, 0L) + 1L);
                        });
            }
        }

        model.addAttribute("assignedExams", assignedExams);
        Set<Integer> completedExamIds = new LinkedHashSet<>(completedResults.keySet());
        long completedCount = assignedExams.stream().filter(e -> completedExamIds.contains(e.getId())).count();
        model.addAttribute("completedExamIds", completedExamIds);
        model.addAttribute("completedResults", completedResults);
        model.addAttribute("attemptCounts", attemptCounts);
        model.addAttribute("completedAssignedCount", completedCount);
        model.addAttribute("pendingAssignedCount", assignedExams.size() - completedCount);
        model.addAttribute("student", student);
        model.addAttribute("now", new Timestamp(System.currentTimeMillis()));
        return "student/exams";
    }

    boolean canTake(Exam exam, User student) {
        if (exam == null || student == null) {
            return false;
        }

        String targetType = exam.getTargetType();
        if (targetType == null || targetType.trim().isEmpty()) {
            targetType = Boolean.FALSE.equals(exam.getIsPublic()) ? "SCHOOL" : "PUBLIC";
        }

        if ("CLASS".equalsIgnoreCase(targetType)) {
            StudentTrackingClass targetClass = exam.getTargetClass();
            StudentTrackingClass studentClass = student.getTrackingClass();
            return targetClass != null && studentClass != null
                    && targetClass.getId() != null && targetClass.getId().equals(studentClass.getId());
        }

        if ("GRADE".equalsIgnoreCase(targetType)) {
            Integer targetGrade = exam.getTargetGrade();
            Integer studentGrade = student.getTrackingClass() == null
                    ? null : student.getTrackingClass().getGrade();
            return sameSchool(student.getSchool(), exam.getSchool())
                    && targetGrade != null && targetGrade.equals(studentGrade);
        }

        if ("SCHOOL".equalsIgnoreCase(targetType)) {
            return sameSchool(student.getSchool(), exam.getSchool());
        }

        return !Boolean.FALSE.equals(exam.getIsPublic())
                || sameSchool(student.getSchool(), exam.getSchool());
    }

    private boolean sameSchool(School studentSchool, School examSchool) {
        return studentSchool != null && examSchool != null
                && studentSchool.getId() != null && studentSchool.getId().equals(examSchool.getId());
    }

    @GetMapping("/student/results/{resultId}")
    public String reviewResult(@PathVariable Integer resultId, Model model) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {
            return "redirect:/login";
        }

        Result result = resultRepository.findById(resultId).orElse(null);
        if (result == null || result.getUsers() == null || result.getExam() == null) {
            return "redirect:/student/exams";
        }

        String currentUsername = authentication.getName();
        if (!currentUsername.equals(result.getUsers().getId())) {
            return "redirect:/student/exams";
        }

        Exam exam = result.getExam();
        User student = result.getUsers();

        // Các lần làm bài của học sinh cho cùng bài thi
        List<Result> allAttempts = resultService.findByHistory(student.getId()).stream()
                .filter(Objects::nonNull)
                .filter(r -> r.getExam() != null && r.getExam().getId() == exam.getId())
                .sorted(Comparator.comparing(Result::getEndTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparingInt(Result::getId))
                .collect(Collectors.toList());

        int currentAttemptIndex = 1;
        for (int i = 0; i < allAttempts.size(); i++) {
            if (allAttempts.get(i).getId() == result.getId()) {
                currentAttemptIndex = i + 1;
                break;
            }
        }

        // Thứ tự câu hỏi trong đề
        Map<Integer, Integer> questionOrderMap = new HashMap<>();
        Map<Integer, Question> examQuestionsMap = new HashMap<>();
        if (exam.getQuestions() != null) {
            for (int i = 0; i < exam.getQuestions().size(); i++) {
                Question q = exam.getQuestions().get(i);
                questionOrderMap.put(q.getQuesId(), i + 1);
                examQuestionsMap.put(q.getQuesId(), q);
            }
        }

        // Phần tự luận
        List<StudentEssayAnswer> essayAnswers = essayAnswerRepository.findByResultIdOrderByIdAsc(resultId);
        essayAnswers.sort(Comparator.comparingInt(a -> a.getQuestion() != null
                ? questionOrderMap.getOrDefault(a.getQuestion().getQuesId(), 999) : 999));

        // Phần trắc nghiệm
        List<Map<String, Object>> mcqList = new ArrayList<>();
        int mcqCorrectCount = 0;
        int mcqWrongCount = 0;
        int mcqUnansweredCount = 0;
        String mcqJson = result.getMcqAnswersJson();
        if (mcqJson != null && !mcqJson.trim().isEmpty()) {
            try {
                List<Map<String, Object>> rawList = objectMapper.readValue(
                        mcqJson, new TypeReference<List<Map<String, Object>>>() {});
                for (Map<String, Object> rawItem : rawList) {
                    Integer qId = rawItem.get("quesId") instanceof Number
                            ? ((Number) rawItem.get("quesId")).intValue() : null;
                    Question q = qId != null ? examQuestionsMap.get(qId) : null;
                    if (q == null && qId != null) {
                        q = questionRepository.findById(qId).orElse(null);
                    }
                    if (q != null) {
                        Map<String, Object> item = new LinkedHashMap<>(rawItem);
                        item.put("title", q.getTitle());
                        item.put("optionA", q.getOptionA());
                        item.put("optionB", q.getOptionB());
                        item.put("optionC", q.getOptionC());
                        item.put("optionD", q.getOptionD());
                        item.put("level", q.getLevel());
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
                        mcqList.add(item);
                    }
                }
            } catch (Exception ignored) {
            }
        } else if (exam.getQuestions() != null) {
            int ord = 0;
            for (Question q : exam.getQuestions()) {
                if (!q.isEssay() && q.getOptionA() != null && !q.getOptionA().isEmpty()) {
                    ord++;
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("quesId", q.getQuesId());
                    item.put("order", ord);
                    item.put("title", q.getTitle());
                    item.put("optionA", q.getOptionA());
                    item.put("optionB", q.getOptionB());
                    item.put("optionC", q.getOptionC());
                    item.put("optionD", q.getOptionD());
                    item.put("level", q.getLevel());
                    item.put("chosen", 0);
                    item.put("correct", q.getAns());
                    item.put("isCorrect", false);
                    mcqUnansweredCount++;
                    mcqList.add(item);
                }
            }
        }

        // Thời gian làm bài
        String durationText = "--";
        if (result.getStartTime() != null && result.getEndTime() != null) {
            long sec = Math.max(0, (result.getEndTime().getTime() - result.getStartTime().getTime()) / 1000);
            durationText = String.format("%02d phút %02d giây", sec / 60, sec % 60);
        }

        model.addAttribute("result", result);
        model.addAttribute("exam", exam);
        model.addAttribute("student", student);
        model.addAttribute("allAttempts", allAttempts);
        model.addAttribute("currentAttemptIndex", currentAttemptIndex);
        model.addAttribute("mcqList", mcqList);
        model.addAttribute("mcqCorrectCount", mcqCorrectCount);
        model.addAttribute("mcqWrongCount", mcqWrongCount);
        model.addAttribute("mcqUnansweredCount", mcqUnansweredCount);
        model.addAttribute("essayAnswers", essayAnswers);
        model.addAttribute("durationText", durationText);
        return "student/exam-review";
    }
}
