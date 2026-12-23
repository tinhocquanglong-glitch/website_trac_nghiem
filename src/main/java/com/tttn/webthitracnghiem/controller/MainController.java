package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.*;
import com.tttn.webthitracnghiem.repository.ResultRepository;
import com.tttn.webthitracnghiem.service.*;
import com.tttn.webthitracnghiem.service.impl.IQServiceImpl;
import com.tttn.webthitracnghiem.service.impl.ResultServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import javax.servlet.http.HttpSession;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import com.tttn.webthitracnghiem.model.StudentEssayAnswer;
import com.tttn.webthitracnghiem.repository.StudentEssayAnswerRepository;
import com.tttn.webthitracnghiem.repository.QuestionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.concurrent.TimeUnit;
import com.tttn.webthitracnghiem.dto.RankItemDTO;

@Controller
public class MainController {
    private boolean status = true;
    private Date timer = null;
    @Autowired
    IQ iqTest;
    @Autowired
    IQuizService qService;

    Boolean submitted = false;

    @Autowired
    IQService iqService;
    @Autowired
    IUserService userService;

    @Autowired
    IResultService rService;

    @Autowired
    IExamService examService;
    @Autowired
    ISubjectService subjectService;
    @Autowired
    IQuestionService questionService;

    @Autowired(required = false)
    StudentTrackingService trackingService;

    @Autowired(required = false)
    private StudentEssayAnswerRepository essayAnswerRepository;

    @Autowired(required = false)
    private QuestionRepository questionRepository;

    @Autowired(required = false)
    private ResultRepository resultRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @ModelAttribute("result")
    public Result getResult() {
        return new Result();
    }

    @ModelAttribute("iq")
    public IQ getIqTest() {
        return iqTest;
    }

    @GetMapping("/total")
    public String home1(Model model) {
        List<Result> sList = qService.getTopScore();
        model.addAttribute("sList", sList);
        int total = userService.findByTotalUser();
        model.addAttribute("total", total);
        return "";
    }

    @GetMapping(value = "/default")
    public String home(Model m) {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof UserDetails) {
            String userName = ((UserDetails) principal).getUsername();
            m.addAttribute("userName", userName);
        }
        List<Result> sList = rService.getTopTen();
        m.addAttribute("sList", sList);
        int total = userService.findByTotalUser();
        String newUser = userService.findByNewUser();
        m.addAttribute("total", total);
        m.addAttribute("newUser", newUser);
        m.addAttribute("subjects", subjectService.getAll());
        m.addAttribute("createExam", new CreateExam());
        return "exam/index";
    }
    @GetMapping("/quiz1")
    public String quiz(){
        return "redirect:/default";
    }
    @PostMapping("/quiz1")
    public String quiz(@ModelAttribute CreateExam createExam, Model m, RedirectAttributes ra) throws ParseException {
        List<Question> questions = questionService.findBySubAndClass(createExam.getSubject().getId(), createExam.getClasses().getId());
        if (questions.size() < createExam.getNumQuestion()) {
            ra.addFlashAttribute("message", "Hệ thống đang cập nhập câu hỏi. Hãy thử lại với lựa chọn khác!!!");
            return "redirect:/default";
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String username = authentication.getName();
        if (username == null) {
            ra.addFlashAttribute("warning", "Vui Lòng Đăng nhập ");
            return "redirect:/";
        }
        submitted = false;
        //Exam exam = examService.findById(35);
        // result.setQuestions(exam);
        User user1 = userService.findById(username);
        iqTest.setUsers(user1);
        iqTest.setStartTime(new Timestamp(System.currentTimeMillis()));
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        timer = new Date(System.currentTimeMillis());
        timer.setMinutes(timer.getMinutes() + createExam.getTime());
        System.out.println(formatter.format(timer));
        QuestionForm qForm = qService.getQuestionsBySubAndClass(createExam.getSubject().getId(), createExam.getClasses().getId(),
                createExam.getNumQuestion());
        m.addAttribute("qForm", qForm);
        List<Result> sList = qService.getTopScore();
        m.addAttribute("sList", sList);
        m.addAttribute("exam", createExam);
        int total = userService.findByTotalUser();
        m.addAttribute("total", total);
        m.addAttribute("futureDate", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(formatter.format(timer)));
        return "exam/quiz";
    }

    public String submit1(int idExam, QuestionForm qForm, Model m, HttpSession session) {
        return submit1(idExam, qForm, java.util.Collections.emptyMap(), m, session);
    }

    @PostMapping("/submit1/{id}")
    public String submit1(@PathVariable(name = "id") int idExam,
                          @ModelAttribute QuestionForm qForm,
                          @RequestParam(required = false) Map<String, String> allParams,
                          Model m, HttpSession session) {
        this.status = true;
        if (!Boolean.TRUE.equals(session.getAttribute("examSubmitted"))) {
            Exam currentExam = examService.findById(idExam);
            boolean practice = currentExam != null && currentExam.isPractice();
            Result currentResult = (Result) session.getAttribute("examResult");
            if (currentResult == null) currentResult = new Result();

            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String username = (authentication != null) ? authentication.getName() : null;
            User student = (username != null) ? userService.findById(username) : null;

            if (!practice && currentExam != null) {
                Integer maxAttempts = currentExam.getMaxAttempts();
                if (maxAttempts != null && maxAttempts > 0 && resultRepository != null && username != null) {
                    long completedAttempts = resultRepository.countAttemptsByExamAndUser(idExam, username);
                    if (completedAttempts >= maxAttempts) {
                        session.setAttribute("examSubmitted", true);
                        return "redirect:/default";
                    }
                }
            }
            if (currentResult.getUsers() == null && student != null) {
                currentResult.setUsers(student);
            }
            if (currentExam != null) {
                currentResult.setExam(currentExam);
                currentResult.setScoreMonth(currentExam.getGradeMonth());
            }
            currentResult.setEndTime(new Timestamp(System.currentTimeMillis()));

            // 1. Phân loại câu hỏi & tính điểm trắc nghiệm theo thang điểm tỷ lệ
            List<Question> dbQuestions = (questionRepository != null) ? questionRepository.findAllId(idExam) : null;
            if (dbQuestions == null || dbQuestions.isEmpty()) {
                if (currentExam != null && currentExam.getQuestions() != null) {
                    dbQuestions = currentExam.getQuestions();
                }
            }

            int correctMcq = 0;
            int totalMcq = 0;
            if (dbQuestions != null && !dbQuestions.isEmpty()) {
                for (Question dbQ : dbQuestions) {
                    if (dbQ.isMultipleChoice() || dbQ.getQuestionType() == null || dbQ.getQuestionType().isEmpty() || "MCQ".equalsIgnoreCase(dbQ.getQuestionType())) {
                        totalMcq++;
                    }
                }
            } else if (qForm != null && qForm.getQuestions() != null) {
                for (Question q : qForm.getQuestions()) {
                    if (q.isMultipleChoice() || q.getQuestionType() == null || q.getQuestionType().isEmpty()) {
                        totalMcq++;
                    }
                }
            }

            double totalEssayMaxScore = currentExam != null ? currentExam.getTotalEssayMaxScore() : 0.0;
            double maxMcqScore = Math.max(0.0, 10.0 - totalEssayMaxScore);
            double pointsPerMcq = totalMcq > 0 ? (maxMcqScore / totalMcq) : 0.0;
            double pointsPerMcqRounded = Math.round(pointsPerMcq * 100.0) / 100.0;

            List<Map<String, Object>> mcqAnswersList = new ArrayList<>();
            int mcqOrder = 0;

            if (dbQuestions != null && !dbQuestions.isEmpty()) {
                for (int i = 0; i < dbQuestions.size(); i++) {
                    Question dbQ = dbQuestions.get(i);
                    boolean isMcq = dbQ.isMultipleChoice() || dbQ.getQuestionType() == null || dbQ.getQuestionType().isEmpty() || "MCQ".equalsIgnoreCase(dbQ.getQuestionType());
                    if (isMcq) {
                        mcqOrder++;
                        int chosen = (qForm != null && qForm.getQuestions() != null && i < qForm.getQuestions().size())
                                ? qForm.getQuestions().get(i).getChose() : 0;
                        int correct = dbQ.getAns();
                        boolean isCorrect = (chosen != 0 && chosen == correct);
                        if (isCorrect) {
                            correctMcq++;
                        }
                        double earned = isCorrect ? pointsPerMcqRounded : 0.0;

                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("quesId", dbQ.getQuesId());
                        item.put("order", mcqOrder);
                        item.put("chosen", chosen);
                        item.put("correct", correct);
                        item.put("isCorrect", isCorrect);
                        item.put("pointEarned", earned);
                        item.put("maxPoint", pointsPerMcqRounded);
                        mcqAnswersList.add(item);
                    }
                }
            } else if (qForm != null && qForm.getQuestions() != null) {
                for (Question q : qForm.getQuestions()) {
                    if (q.isMultipleChoice() || q.getQuestionType() == null || q.getQuestionType().isEmpty()) {
                        mcqOrder++;
                        boolean isCorrect = (q.getAns() == q.getChose());
                        if (isCorrect) {
                            correctMcq++;
                        }
                        double earned = isCorrect ? pointsPerMcqRounded : 0.0;

                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("quesId", q.getQuesId());
                        item.put("order", mcqOrder);
                        item.put("chosen", q.getChose());
                        item.put("correct", q.getAns());
                        item.put("isCorrect", isCorrect);
                        item.put("pointEarned", earned);
                        item.put("maxPoint", pointsPerMcqRounded);
                        mcqAnswersList.add(item);
                    }
                }
            }

            double mcqScore = 0.0;
            if (totalMcq > 0) {
                mcqScore = (1.0 * correctMcq / totalMcq) * maxMcqScore;
                mcqScore = Math.round(mcqScore * 100.0) / 100.0;
            }

            try {
                currentResult.setMcqAnswersJson(objectMapper.writeValueAsString(mcqAnswersList));
            } catch (Exception e) {
                // Ignore serialization error
            }

            currentResult.setMcqMark(mcqScore);
            currentResult.setEssayMark(0.0);

            boolean hasEssay = currentExam != null && currentExam.hasEssay();
            if (hasEssay) {
                currentResult.setGradingStatus("PENDING_ESSAY");
                currentResult.setMark(mcqScore); // tạm thời ghi nhận điểm trắc nghiệm
            } else {
                currentResult.setGradingStatus("GRADED");
                currentResult.setMark(mcqScore);
            }

            qService.saveScore(currentResult);

            // 2. Lưu câu trả lời tự luận của học sinh
            if (hasEssay && currentExam != null && essayAnswerRepository != null) {
                for (Question q : currentExam.getEssayQuestions()) {
                    String content = allParams != null ? allParams.get("essay_content_" + q.getQuesId()) : "";
                    String images = allParams != null ? allParams.get("essay_images_" + q.getQuesId()) : "";

                    StudentEssayAnswer essayAnswer = new StudentEssayAnswer();
                    essayAnswer.setResult(currentResult);
                    essayAnswer.setExam(currentExam);
                    essayAnswer.setStudent(student);
                    essayAnswer.setQuestion(q);
                    essayAnswer.setContent(content != null ? content.trim() : "");
                    essayAnswer.setImageUrls(images != null ? images.trim() : "");
                    essayAnswer.setStatus("SUBMITTED");
                    essayAnswer.setScore(0.0);
                    essayAnswerRepository.save(essayAnswer);
                }
            }

            long millis = currentResult.getStartTime() == null ? 0
                    : currentResult.getEndTime().getTime() - currentResult.getStartTime().getTime();
            String hms = String.format("%02d:%02d:%02d", TimeUnit.MILLISECONDS.toHours(millis),
                    TimeUnit.MILLISECONDS.toMinutes(millis) - TimeUnit.HOURS.toMinutes(TimeUnit.MILLISECONDS.toHours(millis)),
                    TimeUnit.MILLISECONDS.toSeconds(millis) - TimeUnit.MINUTES.toSeconds(TimeUnit.MILLISECONDS.toMinutes(millis)));
            m.addAttribute("time", hms);

            // 3. Tự động đồng bộ điểm vào sổ theo dõi học sinh (chỉ áp dụng ngay nếu đề 100% trắc nghiệm)
            try {
                if (!hasEssay && !practice && currentExam != null && currentExam.getScoreType() != null
                        && !currentExam.getScoreType().trim().isEmpty() && trackingService != null && student != null) {
                    Integer classId = student.getTrackingClass() == null ? null : student.getTrackingClass().getId();
                    if (classId != null) {
                        BigDecimal score10 = BigDecimal.valueOf(Math.round(mcqScore * 100.0) / 100.0);
                        trackingService.recordExamScore(classId, student.getFullName(), currentExam.getScoreType(), score10,
                                currentExam.getGradeMonth(), currentExam.getUsers() == null ? null : currentExam.getUsers().getId(),
                                subjectIdForExam(currentExam), currentExam.getId());
                    }
                }
            } catch (Exception ex) {
                System.err.println("[MainController] Could not sync exam score to student tracking: " + ex.getMessage());
            }

            m.addAttribute("qForm", qForm);
            m.addAttribute("idExam", idExam);
            // The result model attribute is initialized by @ModelAttribute for every request.
            // Replace it with the persisted attempt so the result page can render the student.
            m.addAttribute("result", currentResult);
            session.setAttribute("examSubmitted", true);
            session.removeAttribute("examResult");
        }
        return "exam/resultTest";
    }

    @GetMapping("/quiz1/{id}")
    public String quiz13(@PathVariable("id") int id, Model m, RedirectAttributes ra, HttpSession session) throws ParseException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String username = authentication != null ? authentication.getName() : null;
        if (username == null || "anonymousUser".equalsIgnoreCase(username)) {
            ra.addFlashAttribute("warning", "Bạn phải đăng nhập để làm bài.");
            return "redirect:/";
        }
        Exam exam = examService.findById(id);
        if (exam == null) {
            ra.addFlashAttribute("warning", "Không tìm thấy đề thi.");
            return "redirect:/default";
        }

        // Thi thử là nội dung công khai: bỏ qua khung giờ và mọi giới hạn trường/khối/lớp.
        boolean practice = exam.isPractice();
        if (practice && !Boolean.TRUE.equals(exam.getIsPublic())) {
            ra.addFlashAttribute("warning", "Đề thi thử này không ở chế độ công khai.");
            return "redirect:/practice";
        }

        // 1. Kiểm tra khung giờ thi (startTime, endTime)
        Timestamp now = new Timestamp(System.currentTimeMillis());
        if (!practice && exam.getStartTime() != null && now.before(exam.getStartTime())) {
            SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy HH:mm");
            ra.addFlashAttribute("warning", "Kỳ thi chưa bắt đầu. Thời gian mở đề: " + df.format(exam.getStartTime()));
            return "redirect:/default";
        }
        if (!practice && exam.getEndTime() != null && now.after(exam.getEndTime())) {
            SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy HH:mm");
            ra.addFlashAttribute("warning", "Kỳ thi đã kết thúc vào lúc: " + df.format(exam.getEndTime()));
            return "redirect:/default";
        }

        // 2. Kiểm tra phạm vi giao đề (targetType: PUBLIC, SCHOOL, GRADE, CLASS)
        User student = userService.findById(username);
        if (student == null) {
            ra.addFlashAttribute("warning", "Bạn cần đăng nhập để làm bài.");
            return "redirect:/login";
        }

        String targetType = exam.getTargetType();
        if (practice) {
            targetType = "PUBLIC";
        }
        if (targetType == null || targetType.trim().isEmpty()) {
            targetType = (exam.getIsPublic() == null || exam.getIsPublic()) ? "PUBLIC" : "SCHOOL";
        }

        if (!practice && "SCHOOL".equalsIgnoreCase(targetType)) {
            School studentSchool = student.getSchool();
            School examSchool = exam.getSchool();
            boolean sameSchool = (studentSchool != null && examSchool != null && studentSchool.getId() == examSchool.getId());
            if (!sameSchool) {
                String schoolName = (examSchool != null) ? examSchool.getName() : "nội bộ";
                ra.addFlashAttribute("warning", "Đề thi này chỉ dành riêng cho học sinh trường " + schoolName + ".");
                return "redirect:/default";
            }
        } else if (!practice && "GRADE".equalsIgnoreCase(targetType)) {
            School studentSchool = student.getSchool();
            School examSchool = exam.getSchool();
            boolean sameSchool = (studentSchool != null && examSchool != null && studentSchool.getId() == examSchool.getId());
            if (!sameSchool && examSchool != null) {
                ra.addFlashAttribute("warning", "Đề thi này chỉ dành riêng cho trường " + examSchool.getName() + ".");
                return "redirect:/default";
            }
            Integer targetGrade = exam.getTargetGrade();
            Integer studentGrade = (student.getTrackingClass() != null) ? student.getTrackingClass().getGrade() : null;
            if (targetGrade != null && (studentGrade == null || !targetGrade.equals(studentGrade))) {
                ra.addFlashAttribute("warning", "Đề thi này dành riêng cho học sinh Khối " + targetGrade + ".");
                return "redirect:/default";
            }
        } else if (!practice && "CLASS".equalsIgnoreCase(targetType)) {
            StudentTrackingClass targetClass = exam.getTargetClass();
            StudentTrackingClass studentClass = student.getTrackingClass();
            if (targetClass != null && (studentClass == null || !targetClass.getId().equals(studentClass.getId()))) {
                String className = targetClass.getClassName();
                ra.addFlashAttribute("warning", "Đề thi này chỉ dành riêng cho học sinh lớp " + className + ".");
                return "redirect:/default";
            }
        } else if (!practice) {
            // PUBLIC nhưng isPublic = false
            Boolean isPublic = exam.getIsPublic();
            if (isPublic != null && !isPublic) {
                School studentSchool = student.getSchool();
                School examSchool = exam.getSchool();
                boolean sameSchool = (studentSchool != null && examSchool != null && studentSchool.getId() == examSchool.getId());
                if (!sameSchool) {
                    String schoolName = (examSchool != null) ? examSchool.getName() : "nội bộ";
                    ra.addFlashAttribute("warning", "Đề thi này chỉ dành riêng cho học sinh trường " + schoolName + ".");
                    return "redirect:/default";
                }
            }
        }

        // Tăng lượt thi
        exam.setTurn(exam.getTurn() + 1);
        examService.save(exam);

        // 3. Kiểm tra giới hạn số lượt làm bài (maxAttempts)
        if (!practice) {
            Integer maxAttempts = exam.getMaxAttempts();
            if (maxAttempts != null && maxAttempts > 0 && resultRepository != null) {
                long completedAttempts = resultRepository.countAttemptsByExamAndUser(id, username);
                if (completedAttempts >= maxAttempts) {
                    ra.addFlashAttribute("warning", "Bạn đã sử dụng hết số lượt làm bài cho phép của đề thi này (Đã làm: "
                            + completedAttempts + "/" + maxAttempts + " lượt).");
                    return "redirect:/student/exams";
                }
            }
        }

        User user1 = userService.findById(username);
        Result examResult = new Result();
        examResult.setUsers(user1);
        examResult.setExam(exam);
        examResult.setStartTime(new Timestamp(System.currentTimeMillis()));
        session.setAttribute("examResult", examResult);
        session.setAttribute("examSubmitted", false);
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        if (!exam.isFree()) {
            timer = new Date(System.currentTimeMillis());
            timer.setMinutes(timer.getMinutes() + exam.getTime());
            m.addAttribute("futureDate", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(formatter.format(timer)));
        } else {
            m.addAttribute("isFree", true);
        }
        QuestionForm qForm = qService.getQuestions(id);
        m.addAttribute("qForm", qForm);
        List<Result> sList = qService.getTopScore();
        m.addAttribute("sList", sList);
        int total = userService.findByTotalUser();
        m.addAttribute("total", total);
        m.addAttribute("exam", exam);
        return "exam/quizTest";

    }

    private Integer subjectIdForExam(Exam exam) {
        return exam == null ? null : exam.getResolvedSubjectId();
    }


//    public String beforeQuiz(@PathVariable("id") int id, RedirectAttributes ra) {
//        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
//        String username = authentication.getName();
//        if (username == null) {
//            ra.addFlashAttribute("warning", "Vui Lòng Đăng nhập ");
//            return "redirect:/default";
//        }
//        this.status = true;
//        return "redirect:/quiz1/"+ id;
//    }

    @PostMapping("/submit1")
    public String submit1(@ModelAttribute QuestionForm qForm, Model m) {
        this.status = true;
        if (!submitted) {
            iqTest.setMark(qService.getResult(qForm));
            iqTest.setEndTime(new Timestamp(System.currentTimeMillis()));
            iqService.save(iqTest);
            long millis = iqTest.getEndTime().getTime() - iqTest.getStartTime().getTime();
            String hms = String.format("%02d:%02d:%02d", TimeUnit.MILLISECONDS.toHours(millis),
                    TimeUnit.MILLISECONDS.toMinutes(millis) - TimeUnit.HOURS.toMinutes(TimeUnit.MILLISECONDS.toHours(millis)),
                    TimeUnit.MILLISECONDS.toSeconds(millis) - TimeUnit.MINUTES.toSeconds(TimeUnit.MILLISECONDS.toMinutes(millis)));
            m.addAttribute("time", hms);
            iqTest = new IQ();
            m.addAttribute("qForm", qForm);
            submitted = true;
        }

        return "exam/result";

    }

    @GetMapping("/score/{id}")
    public String score(@PathVariable(name = "id") int idExam, Model m) {
        List<RankItemDTO> rankList = rService.getRankings(null, null, idExam, 50);
        Exam scoreExam = examService.findById(idExam);
        m.addAttribute("rankList", rankList);
        m.addAttribute("scoreExam", scoreExam);
        m.addAttribute("singleExamMode", true);
        return "exam/scoreboard";
    }

    @GetMapping("/scoreboard")
    public String scoreboard(
            @RequestParam(value = "grade", required = false) Integer grade,
            @RequestParam(value = "subjectId", required = false) Integer subjectId,
            @RequestParam(value = "examId", required = false) Integer examId,
            Model m) {
        List<RankItemDTO> rankList = rService.getRankings(grade, subjectId, examId, 50);
        m.addAttribute("rankList", rankList);
        m.addAttribute("selectedGrade", grade);
        m.addAttribute("selectedSubjectId", subjectId);
        m.addAttribute("selectedExamId", examId);
        m.addAttribute("subjects", subjectService.getAll());
        m.addAttribute("exams", rService.getRankExamOptions(grade, subjectId));
        m.addAttribute("grades", Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
        return "exam/scoreboard";
    }

    @GetMapping("/listInformation")
    public String listInformation(Model m) {
        List<Result> sList = rService.getTopTen();
        m.addAttribute("sList", sList);

        return "statistical/ListInformation";
    }

//    @GetMapping("/honorthegoldboard")
//    public String honorthegoldboard(Model m) {
//        int total = userService.findByTotalUser();
//        String newUser = userService.findByNewUser();
//        m.addAttribute("total", total);
//        m.addAttribute("newUser", newUser);
//        return "statistical/HonorTheGoldBoard";
//    }

    @GetMapping("/aboutus")

    public String aboutUS(Model model) {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof UserDetails) {
            String userName = ((UserDetails) principal).getUsername();
            model.addAttribute("userName", userName);
        }
        return "aboutAs";
    }
}
