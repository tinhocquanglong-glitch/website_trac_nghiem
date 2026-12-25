package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.Chapter;
import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.model.Lesson;
import com.tttn.webthitracnghiem.model.Question;
import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.service.IClassesService;
import com.tttn.webthitracnghiem.service.IExamService;
import com.tttn.webthitracnghiem.service.IQuestionService;
import com.tttn.webthitracnghiem.service.ISubjectService;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.IChapterService;
import com.tttn.webthitracnghiem.service.ILessonPlanService;
import com.tttn.webthitracnghiem.service.QuestionFigures;
import com.tttn.webthitracnghiem.service.ai.QuestionDiagramRequest;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;
import java.util.*;

@Controller
public class QuestionController {
    private static final org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(QuestionController.class);
    @Autowired
    private ISubjectService subjectService;
    @Autowired
    private IQuestionService questionService;
    @Autowired
    private IExamService examService;
    @Autowired
    private IClassesService classesService;
    @Autowired
    private IUserService userService;
    @Autowired
    private IChapterService chapterService;
    @Autowired
    private ILessonPlanService lessonPlanService;
    @Autowired
    private com.tttn.webthitracnghiem.service.CurriculumService curriculumService;
    @Autowired
    private com.tttn.webthitracnghiem.repository.QuestionRepository questionRepository;
    @Autowired
    private org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder passwordEncoder;
    @Autowired
    private com.tttn.webthitracnghiem.service.FileContentExtractorService fileContentExtractorService;
    @Autowired
    private com.tttn.webthitracnghiem.service.ai.QuestionGenerationService questionGenerationService;
    @Autowired(required = false)
    private com.tttn.webthitracnghiem.service.AiQuestionExcelExporter aiQuestionExcelExporter;


    @ModelAttribute("exams")
    public Iterable<Exam> exams() {
        return examService.findAll();
    }

    /**
     * Kiểm tra người dùng hiện tại có phải ROLE_TEACHER không (không phải ADMIN)
     */
    private boolean isTeacherOnly(Authentication auth) {
        if (auth == null) return false;
        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        boolean isTeacher = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_TEACHER"));
        return isTeacher && !isAdmin;
    }

    /**
     * Lấy school của user hiện tại (nếu là teacher)
     */
    private School getCurrentUserSchool(Authentication auth) {
        if (auth == null) return null;
        User user = userService.findById(auth.getName());
        return (user != null) ? user.getSchool() : null;
    }

    @GetMapping("/question/list")
    public String showList(@RequestParam("subjectId") Optional<Integer> subjectId,
                           @RequestParam("classId") Optional<Integer> classId,
                           @RequestParam("chapterId") Optional<Integer> chapterId,
                           @RequestParam("keyword") Optional<String> name,
                           @RequestParam(value = "myQuestions", required = false) Boolean myQuestions,
                           @RequestParam("create") Optional<Boolean> create,
                           @RequestParam("update") Optional<Boolean> update,
                           @RequestParam("delete") Optional<Boolean> delete,
                           Model model, @PageableDefault(value = 5) Pageable pageable) {
        Page<Question> questions;
        model.addAttribute("exams", examService.findAll());
        model.addAttribute("subjects", subjectService.findAll());
        model.addAttribute("selectedClassId", classId.orElse(null));
        model.addAttribute("selectedChapterId", chapterId.orElse(null));
        model.addAttribute("myQuestions", Boolean.TRUE.equals(myQuestions));
        model.addAttribute("classes", subjectId.isPresent()
                ? classesService.findAllBySubject(subjectId.get()) : Collections.emptyList());
        Integer viewerSchoolId = curriculumService.schoolIdOf(
                userService.findById(SecurityContextHolder.getContext().getAuthentication().getName()));
        model.addAttribute("chapters", subjectId.isPresent() && classId.isPresent()
                ? curriculumService.findSubjectClass(subjectId.get(), classId.get())
                        .map(subjectClass -> curriculumService.readChapters(viewerSchoolId, subjectClass))
                        .orElse(Collections.emptyList())
                : Collections.emptyList());
        if (create.isPresent()) {
            model.addAttribute("message", "Thêm câu hỏi thành công!");
        }
        if (update.isPresent()) {
            model.addAttribute("message","Chỉnh sửa câu hỏi thành công!");
        }
        if(delete.isPresent()){
            model.addAttribute("message","Xóa câu hỏi thành công!");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean teacherOnly = isTeacherOnly(auth);

        if (Boolean.TRUE.equals(myQuestions)) {
            String currentUserId = auth != null ? auth.getName() : "";
            questions = questionService.findByFiltersAndAuthor(subjectId.orElse(null), classId.orElse(null),
                    chapterId.orElse(null), name.orElse(null), currentUserId, pageable);
        } else if (teacherOnly) {
            // Giáo viên: chỉ thấy câu hỏi public HOẶC của trường mình
            School school = getCurrentUserSchool(auth);
            int schoolId = (school != null) ? school.getId() : 1;

            questions = questionService.findByFiltersAndSchool(subjectId.orElse(null), classId.orElse(null),
                    chapterId.orElse(null), name.orElse(null), schoolId, pageable);
        } else {
            // Admin: thấy tất cả
            questions = questionService.findByFilters(subjectId.orElse(null), classId.orElse(null),
                    chapterId.orElse(null), name.orElse(null), pageable);
        }

        subjectId.ifPresent(value -> model.addAttribute("subjectId", value));
        name.ifPresent(value -> model.addAttribute("keyword", value));
        model.addAttribute("questions", questions);
        model.addAttribute("pendingCount", pendingQuestions(auth).size());
        return "question/listQuestion";
    }

    @GetMapping("/question/editQuest/{id}")
    public String editMember(@PathVariable("id") Integer id, Model model, RedirectAttributes ra) {
        Question question = questionService.findById(id);
        if (question == null) {
            ra.addFlashAttribute("error", "Không tìm thấy câu hỏi.");
            return "redirect:/question/list";
        }

        // Kiểm tra quyền: giáo viên chỉ được sửa câu hỏi do mình tạo
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (isTeacherOnly(auth)) {
            if (question.getAuthor() == null || !auth.getName().equals(question.getAuthor().getId())) {
                ra.addFlashAttribute("error", "Câu hỏi này là của giáo viên khác tạo chứ không phải của bạn tạo.");
                return "redirect:/question/list";
            }
        }

        model.addAttribute("subjects", subjectService.findAll());
        if (question.getLesson() != null) {
            Chapter questionChapter = question.getLesson().getChapter();
            Integer curriculumSchoolId = questionChapter.getSchool() == null ? null : questionChapter.getSchool().getId();
            List<Chapter> chapters = curriculumService.readChapters(curriculumSchoolId, questionChapter.getSubjectClasses());
            for (Chapter chapter : chapters) {
                chapter.setLessons(new LinkedHashSet<>(curriculumService.lessonsOf(chapter)));
            }
            Set<Chapter> chapterSet = new LinkedHashSet<>(chapters);
            question.getLesson().getChapter().getSubjectClasses().setChapters(chapterSet);
            model.addAttribute("classes", classesService.findAllBySubject(question.getLesson().getChapter().getSubjectClasses().getSubject().getId()));
        } else if (question.getSubject() != null) {
            model.addAttribute("classes", classesService.findAllBySubject(question.getSubject().getId()));
        } else {
            model.addAttribute("classes", classesService.findAll());
        }
        model.addAttribute("question", question);
        return "question/editQuestion";
    }

    @PostMapping("/question/update")
    public String update(Question question, RedirectAttributes ra) {
        // The form only carries the editable fields; keep author, source, school and review state.
        Question existing = questionService.findById(question.getQuesId());
        if (existing == null) {
            ra.addFlashAttribute("error", "Không tìm thấy câu hỏi.");
            return "redirect:/question/list";
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (isTeacherOnly(auth)) {
            if (existing.getAuthor() == null || !auth.getName().equals(existing.getAuthor().getId())) {
                ra.addFlashAttribute("error", "Câu hỏi này là của giáo viên khác tạo chứ không phải của bạn tạo.");
                return "redirect:/question/list";
            }
            School school = getCurrentUserSchool(auth);
            if (existing.getSchool() == null && school != null) {
                existing.setSchool(school);
            }
        }
        existing.setTitle(question.getTitle());
        existing.setOptionA(question.getOptionA());
        existing.setOptionB(question.getOptionB());
        existing.setOptionC(question.getOptionC());
        existing.setOptionD(question.getOptionD());
        existing.setAns(question.getAns());
        existing.setLevel(question.getLevel());
        if (question.getIsPublic() != null) {
            existing.setIsPublic(question.getIsPublic());
        }
        if (question.getLesson() != null) {
            existing.setLesson(question.getLesson());
        }
        questionService.save(existing);
        ra.addFlashAttribute("message", "Chỉnh sửa câu hỏi thành công!");
        return "redirect:/question/list";
    }

    private String cleanQuestionSnippet(String title) {
        if (title == null) return "";
        String text = title.replaceAll("<[^>]*>", "").replaceAll("&nbsp;", " ").trim();
        if (text.length() > 60) {
            return text.substring(0, 57) + "...";
        }
        return text;
    }

    @PostMapping("/question/delete")
    public String deleteQuestionPost(@RequestParam("id") Integer id,
                                     @RequestParam(value = "password", required = false) String password,
                                     RedirectAttributes ra) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            ra.addFlashAttribute("error", "Vui lòng đăng nhập để thực hiện thao tác này!");
            return "redirect:/login";
        }
        User currentUser = userService.findById(auth.getName());
        if (currentUser == null) {
            ra.addFlashAttribute("error", "Không tìm thấy thông tin tài khoản!");
            return "redirect:/question/list";
        }

        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        boolean isSchoolAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));

        if (!isAdmin && !isSchoolAdmin) {
            ra.addFlashAttribute("error", "Chỉ Quản trị viên hệ thống hoặc Hiệu trưởng mới có quyền xóa (ẩn) câu hỏi!");
            return "redirect:/question/list";
        }

        Question question = questionService.findById(id);
        if (question == null) {
            ra.addFlashAttribute("error", "Không tìm thấy câu hỏi cần xóa!");
            return "redirect:/question/list";
        }

        if (isSchoolAdmin && !isAdmin) {
            School school = currentUser.getSchool();
            int schoolId = (school != null) ? school.getId() : -1;
            boolean sameSchool = (question.getSchool() != null && question.getSchool().getId() == schoolId);
            if (!sameSchool) {
                ra.addFlashAttribute("error", "Bạn chỉ có thể xóa câu hỏi thuộc trường học của mình!");
                return "redirect:/question/list";
            }
        }

        if (password == null || password.trim().isEmpty() || !passwordEncoder.matches(password.trim(), currentUser.getPassWord())) {
            ra.addFlashAttribute("error", "Mật khẩu xác nhận không chính xác! Không thể xóa (ẩn) câu hỏi.");
            return "redirect:/question/list";
        }

        // Kiểm tra câu hỏi đã được dùng trong đề thi có học sinh làm bài / có điểm chưa
        List<Exam> blockingExams = questionService.findActiveExamsWithResults(id);
        if (!blockingExams.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            sb.append("Không thể xóa câu hỏi ID #").append(id)
              .append(" (\"").append(cleanQuestionSnippet(question.getTitle())).append("\")")
              .append(" vì câu hỏi này đã được sử dụng trong đề thi mà học sinh đã làm bài có điểm: ");
            for (int i = 0; i < blockingExams.size(); i++) {
                Exam e = blockingExams.get(i);
                if (i > 0) sb.append(", ");
                sb.append("\"").append(e.getNameExam()).append("\" (").append(e.getTurn()).append(" lượt làm bài)");
            }
            sb.append(". Để bảo toàn dữ liệu điểm số và lịch sử thi cử của học sinh, hệ thống không cho phép xóa câu hỏi này!");
            ra.addFlashAttribute("error", sb.toString());
            return "redirect:/question/list";
        }

        questionService.delete(question);
        ra.addFlashAttribute("message", "Đã xóa (ẩn) câu hỏi thành công!");
        return "redirect:/question/list";
    }

    @PostMapping("/question/bulk-delete")
    public String bulkDeleteQuestions(@RequestParam(value = "ids", required = false) List<Integer> ids,
                                      @RequestParam(value = "password", required = false) String password,
                                      RedirectAttributes ra) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            ra.addFlashAttribute("error", "Vui lòng đăng nhập để thực hiện thao tác này!");
            return "redirect:/login";
        }
        User currentUser = userService.findById(auth.getName());
        if (currentUser == null) {
            ra.addFlashAttribute("error", "Không tìm thấy thông tin tài khoản!");
            return "redirect:/question/list";
        }

        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        boolean isSchoolAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));

        if (!isAdmin && !isSchoolAdmin) {
            ra.addFlashAttribute("error", "Chỉ Quản trị viên hệ thống hoặc Hiệu trưởng mới có quyền xóa (ẩn) câu hỏi!");
            return "redirect:/question/list";
        }

        if (ids == null || ids.isEmpty()) {
            ra.addFlashAttribute("error", "Vui lòng chọn ít nhất một câu hỏi để xóa!");
            return "redirect:/question/list";
        }

        if (password == null || password.trim().isEmpty() || !passwordEncoder.matches(password.trim(), currentUser.getPassWord())) {
            ra.addFlashAttribute("error", "Mật khẩu xác nhận không chính xác! Không thể xóa (ẩn) câu hỏi.");
            return "redirect:/question/list";
        }

        School school = currentUser.getSchool();
        int userSchoolId = (school != null) ? school.getId() : -1;

        List<Integer> allowedIds = new ArrayList<>();
        List<String> blockedMessages = new ArrayList<>();
        int foreignSchoolCount = 0;

        for (Integer qId : ids) {
            if (qId == null) continue;
            Question q = questionService.findById(qId);
            if (q == null || (q.getStatus() != null && q.getStatus() == 0)) continue;

            // Kiểm tra phân quyền trường học
            if (isSchoolAdmin && !isAdmin) {
                boolean sameSchool = (q.getSchool() != null && q.getSchool().getId() == userSchoolId);
                if (!sameSchool) {
                    foreignSchoolCount++;
                    continue;
                }
            }

            // Kiểm tra câu hỏi đã dùng trong đề thi có điểm chưa
            List<Exam> blockingExams = questionService.findActiveExamsWithResults(qId);
            if (!blockingExams.isEmpty()) {
                StringBuilder examInfo = new StringBuilder();
                for (int i = 0; i < blockingExams.size(); i++) {
                    Exam e = blockingExams.get(i);
                    if (i > 0) examInfo.append(", ");
                    examInfo.append("\"").append(e.getNameExam()).append("\" (").append(e.getTurn()).append(" lượt thi)");
                }
                blockedMessages.add("• Câu hỏi #" + qId + " (\"" + cleanQuestionSnippet(q.getTitle()) + "\") → Đang dùng trong đề thi: " + examInfo.toString());
            } else {
                allowedIds.add(qId);
            }
        }

        if (foreignSchoolCount > 0) {
            ra.addFlashAttribute("error", "Có " + foreignSchoolCount + " câu hỏi không thuộc trường của bạn nên không thể xóa!");
            return "redirect:/question/list";
        }

        // Thực hiện xóa các câu hỏi hợp lệ
        if (!allowedIds.isEmpty()) {
            questionService.deleteByIds(allowedIds);
        }

        if (!blockedMessages.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            sb.append("CẢNH BÁO BẢO TOÀN DỮ LIỆU: Có ").append(blockedMessages.size())
              .append(" câu hỏi KHÔNG THỂ XÓA vì đã được sử dụng trong các đề thi học sinh đã có điểm:\n");
            for (String msg : blockedMessages) {
                sb.append(msg).append("\n");
            }
            if (!allowedIds.isEmpty()) {
                sb.append("→ Hệ thống đã bảo vệ các câu hỏi trên và ĐÃ XÓA THÀNH CÔNG ").append(allowedIds.size()).append(" câu hỏi hợp lệ còn lại.");
                ra.addFlashAttribute("warning", sb.toString());
            } else {
                sb.append("→ Không có câu hỏi nào được xóa do tất cả các câu hỏi bạn chọn đều đã có dữ liệu thi cử của học sinh.");
                ra.addFlashAttribute("error", sb.toString());
            }
        } else {
            ra.addFlashAttribute("message", "Đã xóa (ẩn) thành công " + allowedIds.size() + " câu hỏi đã chọn!");
        }

        return "redirect:/question/list";
    }

    @PostMapping("/question/check-bulk-delete")
    @ResponseBody
    public ResponseEntity<?> checkBulkDeleteUsage(@RequestBody List<Integer> ids) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return ResponseEntity.status(401).body(Map.of("error", "Chưa đăng nhập"));
        }
        if (ids == null || ids.isEmpty()) {
            return ResponseEntity.ok(Map.of("totalSelected", 0, "blockedCount", 0, "allowedCount", 0, "blockedQuestions", Collections.emptyList()));
        }

        List<Map<String, Object>> blockedList = new ArrayList<>();
        int allowedCount = 0;

        for (Integer qId : ids) {
            if (qId == null) continue;
            Question q = questionService.findById(qId);
            if (q == null || (q.getStatus() != null && q.getStatus() == 0)) continue;

            List<Exam> blockingExams = questionService.findActiveExamsWithResults(qId);
            if (!blockingExams.isEmpty()) {
                List<Map<String, Object>> exams = new ArrayList<>();
                for (Exam e : blockingExams) {
                    exams.add(Map.of("name", e.getNameExam(), "turns", e.getTurn()));
                }
                blockedList.add(Map.of(
                    "quesId", qId,
                    "title", cleanQuestionSnippet(q.getTitle()),
                    "exams", exams
                ));
            } else {
                allowedCount++;
            }
        }

        return ResponseEntity.ok(Map.of(
            "totalSelected", ids.size(),
            "blockedCount", blockedList.size(),
            "allowedCount", allowedCount,
            "blockedQuestions", blockedList
        ));
    }

    @GetMapping("/question/delete/{id}")
    public String deleteLegacy(@PathVariable("id") Integer id, RedirectAttributes ra) {
        ra.addFlashAttribute("error", "Thao tác xóa yêu cầu xác thực mật khẩu qua biểu mẫu bảo mật!");
        return "redirect:/question/list";
    }

    /** Questions waiting for a teacher's review (e.g. generated by AI) in the viewer's school; all for the admin. */
    @GetMapping("/question/review")
    public String review(Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        List<Question> pending = pendingQuestions(auth);
        model.addAttribute("pendingQuestions", pending);

        // Subject statistics
        Map<String, Long> subjectStats = new LinkedHashMap<>();
        for (Question q : pending) {
            String sName = q.getEffectiveSubjectName();
            if (sName == null || sName.trim().isEmpty()) {
                sName = "Môn khác";
            }
            subjectStats.put(sName, subjectStats.getOrDefault(sName, 0L) + 1L);
        }
        List<Map.Entry<String, Long>> sortedSubjects = new ArrayList<>(subjectStats.entrySet());
        sortedSubjects.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        Map<String, Long> sortedSubjectStats = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : sortedSubjects) {
            sortedSubjectStats.put(entry.getKey(), entry.getValue());
        }
        model.addAttribute("subjectStats", sortedSubjectStats);
        model.addAttribute("totalPending", pending.size());

        // Grade list for filtering
        Set<String> grades = new TreeSet<>();
        for (Question q : pending) {
            String gName = q.getEffectiveClassesDisplayName();
            if (gName != null && !gName.trim().isEmpty()) {
                grades.add(gName);
            }
        }
        model.addAttribute("grades", grades);

        return "question/review";
    }

    @PostMapping("/question/{id}/approve")
    public String approve(@PathVariable("id") Integer id, RedirectAttributes ra) {
        Question question = questionService.findById(id);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (question == null || !canReview(auth, question)) {
            ra.addFlashAttribute("error", "Bạn không có quyền duyệt câu hỏi này.");
            return "redirect:/question/review";
        }
        question.setReviewStatus(Question.REVIEW_APPROVED);
        questionService.save(question);
        ra.addFlashAttribute("message", "Đã duyệt câu hỏi; câu hỏi đã dùng được trong đề thi.");
        return "redirect:/question/review";
    }

    private List<Question> pendingQuestions(Authentication auth) {
        if (auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))) {
            return questionRepository.findByReviewStatusOrderByQuesIdDesc(Question.REVIEW_PENDING);
        }
        School school = getCurrentUserSchool(auth);
        return school == null ? Collections.emptyList()
                : questionRepository.findByReviewStatusAndSchool_IdOrderByQuesIdDesc(Question.REVIEW_PENDING, school.getId());
    }

    private boolean canReview(Authentication auth, Question question) {
        if (auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))) {
            return true;
        }
        School school = getCurrentUserSchool(auth);
        return school != null && question.getSchool() != null && school.getId().equals(question.getSchool().getId());
    }

    @GetMapping("/question/create")
    public String create(Model model) {
        model.addAttribute("question", new Question());
        model.addAttribute("subjects", subjectService.findAll());
        model.addAttribute("allClasses", classesService.findAll());
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        User user = auth == null ? null : userService.findById(auth.getName());
        model.addAttribute("lessonPlanGrades", user == null
                ? Collections.emptyList() : lessonPlanService.findGrades(user, false));
        return "question/createQuestion";
    }

    @PostMapping("/question/create")
    public String save(@Valid @ModelAttribute Question question, BindingResult bindingResult, Model model, RedirectAttributes ra) {
        if (bindingResult.hasFieldErrors()) {
            return "question/createQuestion";
        }

        // Tự động gán author, school và isPublic cho giáo viên
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        User currentUser = auth == null ? null : userService.findById(auth.getName());
        if (currentUser != null) {
            question.setAuthor(currentUser);
        }
        if (isTeacherOnly(auth)) {
            School school = getCurrentUserSchool(auth);
            if (school != null) {
                question.setSchool(school);
            }
            // Nếu chưa set isPublic thì mặc định false (private của trường)
            if (question.getIsPublic() == null) {
                question.setIsPublic(false);
            }
        } else {
            // Admin: mặc định public nếu chưa chọn
            if (question.getIsPublic() == null) {
                question.setIsPublic(true);
            }
        }

        ra.addFlashAttribute("message", "Thêm câu hỏi thành công");
        questionService.save(question);
        return "redirect:/question/list";
    }

    @GetMapping({"/question/ai-generate-from-file", "/question/ai-generate"})
    public String showAiGenerateFromFilePage(@RequestParam(value = "subjectId", required = false) Integer subjectId,
                                            @RequestParam(value = "classId", required = false) Integer classId,
                                            @RequestParam(value = "questionType", required = false) String questionType,
                                            Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return "redirect:/login";
        }
        User user = userService.findById(auth.getName());
        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        boolean isSchoolAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));
        boolean isTeacher = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_TEACHER"));

        if (!isAdmin && !isSchoolAdmin && !isTeacher) {
            return "redirect:/question/list";
        }

        model.addAttribute("currentUser", user);
        model.addAttribute("subjects", subjectService.findAll());
        model.addAttribute("classesList", classesService.findAll());
        model.addAttribute("isAiAvailable", questionGenerationService.isAvailable());
        model.addAttribute("selectedSubjectId", subjectId);
        model.addAttribute("selectedClassId", classId);
        model.addAttribute("selectedQuestionType", questionType);
        return "question/aiGenerateFromFile";
    }

    @PostMapping("/question/ai-generate-from-file/preview")
    @ResponseBody
    public org.springframework.http.ResponseEntity<?> previewAiQuestionsFromFile(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam("subjectId") Integer subjectId,
            @RequestParam(value = "classId", required = false) Integer classId,
            @RequestParam(value = "count", defaultValue = "5") int count,
            @RequestParam(value = "questionType", defaultValue = "MULTIPLE_CHOICE") String questionType,
            @RequestParam(required = false) QuestionDiagramRequest.Mode diagramMode,
            @RequestParam(defaultValue = "0") int diagramCount) {
        try {
            if (file == null || file.isEmpty()) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", "Vui lòng chọn file Kế hoạch bài dạy (.docx, .doc, .pdf, .txt)."));
            }
            if (subjectId == null) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", "Vui lòng chọn môn học."));
            }
            com.tttn.webthitracnghiem.model.Subject subject = subjectService.findById(subjectId);
            if (subject == null) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", "Không tìm thấy môn học đã chọn."));
            }

            Integer grade = null;
            if (classId != null) {
                com.tttn.webthitracnghiem.model.Classes cls = classesService.findById(classId);
                if (cls != null) {
                    grade = cls.getGrade();
                }
            }

            // Trích xuất nội dung văn bản từ file (Word, PDF, Text)
            String extractedText = fileContentExtractorService.extractText(file);
            if (extractedText == null || extractedText.isBlank()) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", "Không thể đọc được nội dung văn bản từ file tải lên."));
            }

            boolean isEssay = Question.TYPE_ESSAY.equalsIgnoreCase(questionType);
            var diagrams = QuestionDiagramRequest.of(diagramMode, diagramCount, Math.min(count, isEssay ? 20 : 30));

            if (isEssay) {
                // Gọi AI sinh câu hỏi tự luận kèm Barem chấm điểm checklist (Rubrics)
                List<com.tttn.webthitracnghiem.service.ai.GeneratedEssayQuestion> generatedEssayQuestions =
                        questionGenerationService.generateEssayQuestionsFromUploadedFile(subject.getName(), grade, extractedText, count, diagrams);

                if (generatedEssayQuestions == null || generatedEssayQuestions.isEmpty()) {
                    return org.springframework.http.ResponseEntity.ok(Map.of(
                            "success", false,
                            "message", "AI không thể trích xuất kiến thức hoặc không sinh được câu hỏi tự luận nào từ file này."));
                }

                return org.springframework.http.ResponseEntity.ok(Map.of(
                        "success", true,
                        "questionType", Question.TYPE_ESSAY,
                        "count", generatedEssayQuestions.size(),
                        "questions", generatedEssayQuestions,
                        "figures", figurePreviews(generatedEssayQuestions.stream().map(q -> q.geometry()).toList(), diagrams),
                        "subjectName", subject.getName()));
            } else {
                // Gọi AI phân tích và sinh câu hỏi trắc nghiệm (lọc bỏ phần nghiệp vụ sư phạm)
                List<com.tttn.webthitracnghiem.service.ai.GeneratedQuestion> generatedQuestions =
                        questionGenerationService.generateQuestionsFromUploadedFile(subject.getName(), grade, extractedText, count, diagrams);

                if (generatedQuestions == null || generatedQuestions.isEmpty()) {
                    return org.springframework.http.ResponseEntity.ok(Map.of(
                            "success", false,
                            "message", "AI không thể trích xuất kiến thức hoặc không sinh được câu hỏi nào từ file này."));
                }

                return org.springframework.http.ResponseEntity.ok(Map.of(
                        "success", true,
                        "questionType", Question.TYPE_MULTIPLE_CHOICE,
                        "count", generatedQuestions.size(),
                        "questions", generatedQuestions,
                        "figures", figurePreviews(generatedQuestions.stream().map(q -> q.geometry()).toList(), diagrams),
                        "subjectName", subject.getName()));
            }
        } catch (IllegalArgumentException ex) {
            return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            return org.springframework.http.ResponseEntity.status(500).body(Map.of("success", false, "message", "Lỗi hệ thống khi sinh câu hỏi: " + ex.getMessage()));
        }
    }

    private List<FigurePreview> figurePreviews(List<JsonNode> geometries, QuestionDiagramRequest request) {
        if (request == null) return List.of();
        List<FigurePreview> previews = new ArrayList<>();
        for (int i = 0; i < geometries.size() && i < request.count(); i++) {
            JsonNode geometry = geometries.get(i);
            try {
                if (!request.matches(geometry)) {
                    throw new IllegalArgumentException("Câu này chưa có dữ kiện cho đúng loại hình đã chọn.");
                }
                previews.add(new FigurePreview(QuestionFigures.geometry(geometry, 0).dataUrl(), null));
            } catch (IllegalArgumentException problem) {
                previews.add(new FigurePreview(null, problem.getMessage()));
            }
        }
        return previews;
    }

    public record FigurePreview(String image, String error) { }
    public record FigureDraft(JsonNode geometry, int view) { }

    @PostMapping("/question/ai-generate-from-file/figure")
    @ResponseBody
    public ResponseEntity<?> previewQuestionFigure(@RequestBody FigureDraft draft) {
        try {
            return ResponseEntity.ok(new FigurePreview(QuestionFigures.geometry(draft.geometry(), draft.view()).dataUrl(), null));
        } catch (IllegalArgumentException problem) {
            return ResponseEntity.badRequest().body(new FigurePreview(null, problem.getMessage()));
        }
    }

    @PostMapping("/question/ai-generate-from-file/save")
    @ResponseBody
    public org.springframework.http.ResponseEntity<?> saveAiQuestionsFromFile(
            @RequestBody com.tttn.webthitracnghiem.model.SaveAiQuestionsRequest request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            User user = (auth != null && auth.getName() != null) ? userService.findById(auth.getName()) : null;

            if (request == null || request.getSubjectId() == null) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", "Thiếu thông tin môn học."));
            }
            if (request.getQuestions() == null || request.getQuestions().isEmpty()) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", "Không có câu hỏi nào để lưu."));
            }
            if (request.getQuestions().size() > 30 || request.getQuestions().stream().anyMatch(Objects::isNull)) {
                throw new IllegalArgumentException("Danh sách câu hỏi không hợp lệ.");
            }
            long imageSize = request.getQuestions().stream().map(item -> item.getImage())
                    .filter(Objects::nonNull).mapToLong(String::length).sum();
            if (imageSize > 8400000) throw new IllegalArgumentException("Tổng dung lượng ảnh quá lớn. Hãy chia thành nhiều lần lưu.");

            com.tttn.webthitracnghiem.model.Subject subject = subjectService.findById(request.getSubjectId());
            if (subject == null) {
                return org.springframework.http.ResponseEntity.badRequest().body(Map.of("success", false, "message", "Môn học không tồn tại."));
            }

            com.tttn.webthitracnghiem.model.Classes cls = null;
            if (request.getClassId() != null) {
                cls = classesService.findById(request.getClassId());
            }

            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();

            List<Question> pendingSave = new ArrayList<>();
            for (com.tttn.webthitracnghiem.model.SaveAiQuestionsRequest.QuestionItem item : request.getQuestions()) {
                int number = pendingSave.size() + 1;
                if (item.getTitle() == null || item.getTitle().isBlank()) {
                    throw new IllegalArgumentException("Câu " + number + " chưa có nội dung.");
                }

                Question q = new Question();
                q.setTitle(org.springframework.web.util.HtmlUtils.htmlEscape(item.getTitle().trim()));
                try {
                    JsonNode geometry = item.getGeometry();
                    boolean hasGeometry = geometry != null && !geometry.isNull();
                    if (hasGeometry && item.getImage() != null) {
                        throw new IllegalArgumentException("Chỉ dùng một hình trong một câu hỏi.");
                    }
                    if (item.getImage() != null) q.setFigure(QuestionFigures.attachment(item.getImage()));
                    else if (hasGeometry) q.setFigure(QuestionFigures.geometry(geometry, item.getView()));
                    else if (item.isFigureRequired()) throw new IllegalArgumentException("Cần hình hợp lệ trước khi lưu.");
                } catch (IllegalArgumentException problem) {
                    throw new IllegalArgumentException("Câu " + number + ": " + problem.getMessage());
                }
                q.setLevel(item.getLevel() >= 1 && item.getLevel() <= 3 ? item.getLevel() : 1);

                boolean isEssay = Question.TYPE_ESSAY.equalsIgnoreCase(item.getQuestionType())
                        || (item.getRubrics() != null && !item.getRubrics().isEmpty());

                if (isEssay) {
                    q.setQuestionType(Question.TYPE_ESSAY);
                    q.setMaxScore(item.getMaxScore() != null ? item.getMaxScore()
                            : (q.getLevel() == 3 ? 2.0 : (q.getLevel() == 2 ? 1.5 : 1.0)));
                    q.setOptionA(item.getSampleAnswer() != null ? item.getSampleAnswer().trim() : "");
                    q.setOptionB("");
                    q.setOptionC("");
                    q.setOptionD("");
                    q.setAns(1);
                    if (item.getRubrics() != null && !item.getRubrics().isEmpty()) {
                        q.setRubricJson(mapper.writeValueAsString(item.getRubrics()));
                    }
                } else {
                    q.setQuestionType(Question.TYPE_MULTIPLE_CHOICE);
                    q.setMaxScore(null);
                    q.setOptionA(item.getOptionA() != null ? item.getOptionA().trim() : "");
                    q.setOptionB(item.getOptionB() != null ? item.getOptionB().trim() : "");
                    q.setOptionC(item.getOptionC() != null ? item.getOptionC().trim() : "");
                    q.setOptionD(item.getOptionD() != null ? item.getOptionD().trim() : "");
                    q.setAns(item.getAns() >= 1 && item.getAns() <= 4 ? item.getAns() : 1);
                }

                q.setSubject(subject);
                q.setClasses(cls);
                q.setAuthor(user);
                q.setSchool(user != null ? user.getSchool() : null);
                q.setSource(Question.SOURCE_AI);
                q.setReviewStatus(Question.REVIEW_APPROVED);
                q.setIsPublic(true);
                q.setStatus(1);

                pendingSave.add(q);
            }

            questionRepository.saveAll(pendingSave);
            int savedCount = pendingSave.size();
            return org.springframework.http.ResponseEntity.ok(Map.of(
                    "success", true,
                    "count", savedCount,
                    "redirectUrl", "/question/list",
                    "message", "Đã lưu thành công " + savedCount + " câu hỏi vào ngân hàng!"));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", ex.getMessage()));
        } catch (Exception ex) {
            logger.error("Lỗi khi lưu câu hỏi AI vào ngân hàng: ", ex);
            return org.springframework.http.ResponseEntity.status(500).body(Map.of("success", false, "message", "Lỗi khi lưu câu hỏi: " + ex.getMessage()));
        }
    }

    @PostMapping("/question/ai-generate-from-file/export-excel")
    @ResponseBody
    public org.springframework.http.ResponseEntity<?> exportAiQuestionsToExcel(
            @RequestBody com.tttn.webthitracnghiem.model.SaveAiQuestionsRequest request) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated()) {
                return org.springframework.http.ResponseEntity.status(401).body("Chưa đăng nhập.");
            }

            if (request == null || request.getQuestions() == null || request.getQuestions().isEmpty()) {
                return org.springframework.http.ResponseEntity.badRequest().body("Không có câu hỏi nào để xuất.");
            }

            String subjectName = request.getSubjectName();
            if ((subjectName == null || subjectName.isBlank()) && request.getSubjectId() != null) {
                com.tttn.webthitracnghiem.model.Subject subject = subjectService.findById(request.getSubjectId());
                if (subject != null) {
                    subjectName = subject.getName();
                }
            }
            if (subjectName == null || subjectName.isBlank()) {
                subjectName = "MonHoc";
            }

            if (aiQuestionExcelExporter == null) {
                aiQuestionExcelExporter = new com.tttn.webthitracnghiem.service.AiQuestionExcelExporter();
            }

            byte[] excelBytes = aiQuestionExcelExporter.export(subjectName, request.getQuestions());

            int count = request.getQuestions().size();
            String cleanSubject = subjectName.trim().replaceAll("[/\\:*?\"<>|]", "_");
            String asciiFilename = java.text.Normalizer.normalize(cleanSubject, java.text.Normalizer.Form.NFD)
                    .replaceAll("\\p{M}", "")
                    .replace('đ', 'd').replace('Đ', 'D')
                    .replaceAll("[^a-zA-Z0-9_-]", "_") + "-" + count + "_cau_hoi.xlsx";

            org.springframework.http.ContentDisposition contentDisposition = org.springframework.http.ContentDisposition.attachment()
                    .filename(asciiFilename, java.nio.charset.StandardCharsets.UTF_8)
                    .build();

            return org.springframework.http.ResponseEntity.ok()
                    .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                    .body(excelBytes);
        } catch (Exception ex) {
            return org.springframework.http.ResponseEntity.status(500).body("Lỗi khi tạo file Excel: " + ex.getMessage());
        }
    }
}
