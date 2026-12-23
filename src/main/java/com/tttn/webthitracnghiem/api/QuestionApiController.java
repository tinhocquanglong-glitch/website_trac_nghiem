package com.tttn.webthitracnghiem.api;

import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.model.Question;
import com.tttn.webthitracnghiem.model.User;
import org.springframework.web.bind.WebDataBinder;
import com.tttn.webthitracnghiem.service.IExamService;
import com.tttn.webthitracnghiem.service.IQuestionService;
import com.tttn.webthitracnghiem.service.ILessonPlanService;
import com.tttn.webthitracnghiem.repository.LessonRepository;
import com.tttn.webthitracnghiem.repository.LessonPlanLessonRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/question")
public class QuestionApiController {
    @Autowired
    private IQuestionService questionService;
    @Autowired
    private IExamService examService;
    @Autowired
    private LessonRepository lessonRepository;
    @Autowired
    private LessonPlanLessonRepository lessonPlanLessonRepository;
    @Autowired
    private ILessonPlanService lessonPlanService;
    @Autowired
    private com.tttn.webthitracnghiem.service.CurriculumService curriculumService;
    @Autowired
    private com.tttn.webthitracnghiem.service.ExamScopeService examScopeService;
    @Autowired
    private com.tttn.webthitracnghiem.service.IUserService userService;
    @Autowired
    private com.tttn.webthitracnghiem.repository.SubjectRepository subjectRepository;
    @Autowired
    private com.tttn.webthitracnghiem.repository.ClassesRepository classesRepository;
    @Autowired
    private com.tttn.webthitracnghiem.repository.QuestionRepository questionRepository;

    @GetMapping
    public ResponseEntity<List<Question>> getAll(){
        return ResponseEntity.ok(questionService.getAll());
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> save(@ModelAttribute Question question,
                                  @RequestParam(value = "creationOption", required = false, defaultValue = "1") Integer creationOption,
                                  @RequestParam(value = "lesson", required = false) Integer lessonId,
                                  @RequestParam(value = "lessonPlanLessonId", required = false) Integer lessonPlanLessonId,
                                  @RequestParam(value = "subjects", required = false) Integer subjectId,
                                  @RequestParam(value = "classId", required = false) Integer classId){
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        User author = auth == null ? null : userService.findById(auth.getName());
        boolean admin = auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
        Integer schoolId = curriculumService.schoolIdOf(author);

        if (!admin) {
            boolean schoolAdmin = auth != null && auth.getAuthorities().contains(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));
            if (!schoolAdmin && question.getQuesId() > 0) {
                Question existing = questionService.findById(question.getQuesId());
                if (existing != null && (existing.getAuthor() == null || !auth.getName().equals(existing.getAuthor().getId()))) {
                    return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN).body("Câu hỏi này là của giáo viên khác tạo chứ không phải của bạn tạo.");
                }
            }
        }

        question.setSource(Question.SOURCE_MANUAL);
        question.setReviewStatus(Question.REVIEW_APPROVED);
        question.setAuthor(author);
        if (question.getSchool() == null && author != null) {
            question.setSchool(author.getSchool());
        }
        if (question.getIsPublic() == null) {
            question.setIsPublic(true);
        }

        if (Question.TYPE_ESSAY.equalsIgnoreCase(question.getQuestionType())) {
            question.setQuestionType(Question.TYPE_ESSAY);
            if (question.getMaxScore() == null || question.getMaxScore() <= 0) {
                question.setMaxScore(question.getLevel() == 3 ? 2.0 : (question.getLevel() == 2 ? 1.5 : 1.0));
            }
            if (question.getAns() == 0) {
                question.setAns(1);
            }
        } else {
            question.setQuestionType(Question.TYPE_MULTIPLE_CHOICE);
        }

        // Option 3: Lấy theo giáo án của mình (KHBD)
        if (lessonPlanLessonId != null) {
            return lessonPlanLessonRepository.findById(lessonPlanLessonId).map(customLesson -> {
                if (auth == null || !lessonPlanService.canView(customLesson.getChapter().getLessonPlan(), auth.getName(), privileged(auth))) {
                    return ResponseEntity.status(403).body("Bạn không có quyền dùng bài học trong giáo án này.");
                }
                if (subjectId != null && (customLesson.getChapter() == null
                        || customLesson.getChapter().getLessonPlan() == null
                        || customLesson.getChapter().getLessonPlan().getSubject() == null
                        || !subjectId.equals(customLesson.getChapter().getLessonPlan().getSubject().getId()))) {
                    return ResponseEntity.badRequest().body("Bài học không thuộc môn học đã chọn.");
                }
                question.setLesson(null);
                question.setLessonPlanLesson(customLesson);
                if (customLesson.getChapter() != null && customLesson.getChapter().getLessonPlan() != null) {
                    question.setSubject(customLesson.getChapter().getLessonPlan().getSubject());
                    question.setClasses(customLesson.getChapter().getLessonPlan().getGrade());
                }
                questionService.save(question);
                return ResponseEntity.ok(question);
            }).orElseGet(() -> ResponseEntity.notFound().build());
        }

        // Option 2: Lấy theo khung chương trình
        if (lessonId != null) {
            return lessonRepository.findById(lessonId).map(lesson -> {
                if (!admin && lesson.getChapter() != null && lesson.getChapter().getSubjectClasses() != null
                        && !curriculumService.belongsTo(lesson, schoolId, lesson.getChapter().getSubjectClasses())) {
                    return ResponseEntity.status(403).body("Bài học không thuộc chương trình học của trường bạn.");
                }
                if (subjectId != null && (lesson.getChapter() == null || lesson.getChapter().getSubjectClasses() == null
                        || lesson.getChapter().getSubjectClasses().getSubject() == null
                        || lesson.getChapter().getSubjectClasses().getSubject().getId() != subjectId)) {
                    return ResponseEntity.badRequest().body("Bài học không thuộc môn học đã chọn.");
                }
                if (classId != null && (lesson.getChapter() == null || lesson.getChapter().getSubjectClasses() == null
                        || lesson.getChapter().getSubjectClasses().getClasses() == null
                        || lesson.getChapter().getSubjectClasses().getClasses().getId() != classId)) {
                    return ResponseEntity.badRequest().body("Bài học không thuộc lớp đã chọn.");
                }
                question.setLesson(lesson);
                question.setLessonPlanLesson(null);
                if (lesson.getChapter() != null && lesson.getChapter().getSubjectClasses() != null) {
                    question.setSubject(lesson.getChapter().getSubjectClasses().getSubject());
                    question.setClasses(lesson.getChapter().getSubjectClasses().getClasses());
                }
                questionService.save(question);
                return ResponseEntity.ok(question);
            }).orElseGet(() -> ResponseEntity.notFound().build());
        }

        // Option 1: Chỉ chọn tên môn học
        if (subjectId == null) {
            return ResponseEntity.badRequest().body("Vui lòng chọn môn học cho câu hỏi.");
        }
        com.tttn.webthitracnghiem.model.Subject subject = subjectRepository.findById(subjectId).orElse(null);
        if (subject == null) {
            return ResponseEntity.badRequest().body("Không tìm thấy môn học đã chọn.");
        }
        question.setSubject(subject);
        if (classId != null) {
            com.tttn.webthitracnghiem.model.Classes cls = classesRepository.findById(classId).orElse(null);
            question.setClasses(cls);
        }
        question.setLesson(null);
        question.setLessonPlanLesson(null);
        questionService.save(question);
        return ResponseEntity.ok(question);
    }

    /** Approved questions an exam over these curriculum lessons can use (see ExamScopeService). */
    @GetMapping("/by-subject")
    public ResponseEntity<?> bySubject(@RequestParam("subjectId") int subjectId,
                                       @RequestParam(value = "classId", required = false) Integer classId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        User user = auth == null ? null : userService.findById(auth.getName());
        Integer schoolId = curriculumService.schoolIdOf(user);
        boolean admin = auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));

        List<Question> questions;
        if (classId != null) {
            questions = questionRepository.findBySubAndClass(subjectId, classId);
        } else {
            questions = questionRepository.findBySubject(subjectId);
        }

        List<PoolItem> items = new java.util.ArrayList<>();
        for (Question q : questions) {
            if (q.getStatus() != null && q.getStatus() != 1) continue;
            if (admin || q.getSchool() == null || (schoolId != null && schoolId.equals(q.getSchool().getId())) || Boolean.TRUE.equals(q.getIsPublic()) || q.getIsPublic() == null) {
                items.add(new PoolItem(q));
            }
        }
        return ResponseEntity.ok(items);
    }

    @GetMapping("/pool")
    public ResponseEntity<?> pool(@RequestParam("lessonIds") List<Integer> lessonIds) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        User user = auth == null ? null : userService.findById(auth.getName());
        try {
            List<PoolItem> items = new java.util.ArrayList<>();
            for (Question question : examScopeService.questionPool(lessonIds, user)) {
                items.add(new PoolItem(question));
            }
            return ResponseEntity.ok(items);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(ex.getMessage());
        } catch (SecurityException ex) {
            return ResponseEntity.status(403).body(ex.getMessage());
        }
    }

    @InitBinder("question")
    public void protectServerManagedFields(WebDataBinder binder) {
        binder.setDisallowedFields("author", "source", "reviewStatus", "sourcePlanLessonId");
    }

    /** Flat view of a pool question with its curriculum place, for the exam form table. */
    public static class PoolItem {
        public final int quesId;
        public final String title;
        public final String optionA;
        public final String optionB;
        public final String optionC;
        public final String optionD;
        public final int ans;
        public final int level;
        public final Integer lessonId;
        public final String lessonName;
        public final Integer chapterId;
        public final String chapterName;
        public final boolean shared;
        public final String questionType;
        public final Double maxScore;
        public final String rubricJson;

        PoolItem(Question question) {
            this.quesId = question.getQuesId();
            this.title = question.getTitle();
            this.optionA = question.getOptionA();
            this.optionB = question.getOptionB();
            this.optionC = question.getOptionC();
            this.optionD = question.getOptionD();
            this.ans = question.getAns();
            this.level = question.getLevel();
            this.lessonId = question.getEffectiveLessonId();
            this.lessonName = question.getEffectiveLessonName();
            this.chapterId = question.getEffectiveChapterId();
            this.chapterName = question.getEffectiveChapterName();
            this.shared = question.getLesson() != null
                    && question.getLesson().getChapter() != null
                    && question.getLesson().getChapter().getSchool() != null
                    && question.getSchool() != null
                    && !question.getSchool().getId().equals(question.getLesson().getChapter().getSchool().getId());
            this.questionType = question.getQuestionType();
            this.maxScore = question.getMaxScore();
            this.rubricJson = question.getRubricJson();
        }
    }
    @GetMapping("/{id}")
    public ResponseEntity<List<Question>> getByLesson(@PathVariable Integer id){
        return ResponseEntity.ok(questionService.findByLessonId(id));
    }

    @GetMapping("/custom/{id}")
    public ResponseEntity<List<Question>> getByCustomLesson(@PathVariable Integer id){
        return ResponseEntity.ok(questionService.findByLessonPlanLessonId(id));
    }

    private boolean privileged(Authentication auth) {
        return auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                || auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));
    }
    @GetMapping("/list")
    public ResponseEntity<List<Question>> getByExam(@RequestParam("exId") Integer id){
        return ResponseEntity.ok(questionService.findByExam(id));
    }
    @GetMapping("/getBySubAndClass/{sub}/{classes}")
    public ResponseEntity<?> getBy(@PathVariable Optional<Integer> sub, @PathVariable Optional<Integer> classes){
        if(classes.isPresent()){
            return ResponseEntity.ok(questionService.findBySubAndClass(sub.get(),classes.get()));
        } else {
            return ResponseEntity.ok(questionService.findBySub(sub.get()));
        }
    }
    @DeleteMapping(value = "/{id}")
    public ResponseEntity<?> remove(@PathVariable Integer id){
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !privileged(auth)) {
            return ResponseEntity.status(403).body("Chỉ Quản trị viên hoặc Hiệu trưởng mới có quyền xóa (ẩn) câu hỏi.");
        }
        Question question = questionService.findById(id);
        if (question == null) {
            return ResponseEntity.notFound().build();
        }
        List<com.tttn.webthitracnghiem.model.Exam> blockingExams = questionService.findActiveExamsWithResults(id);
        if (!blockingExams.isEmpty()) {
            return ResponseEntity.badRequest().body("Không thể xóa câu hỏi này vì đã được sử dụng trong đề thi đã có học sinh làm bài có điểm!");
        }
        // Xóa mềm: đánh dấu status = 0, bảo toàn dữ liệu các đề thi đã gắn câu hỏi này
        questionService.delete(question);
        return ResponseEntity.ok(id);
    }

    private boolean canReview(Authentication auth, Question question) {
        if (auth == null || question == null) return false;
        if (auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))) {
            return true;
        }
        User user = userService.findById(auth.getName());
        if (user == null || user.getSchool() == null) return false;
        return question.getSchool() != null && user.getSchool().getId().equals(question.getSchool().getId());
    }

    private List<Question> pendingQuestions(Authentication auth) {
        if (auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))) {
            return questionRepository.findByReviewStatusOrderByQuesIdDesc(Question.REVIEW_PENDING);
        }
        User user = auth == null ? null : userService.findById(auth.getName());
        if (user == null || user.getSchool() == null) {
            return Collections.emptyList();
        }
        return questionRepository.findByReviewStatusAndSchool_IdOrderByQuesIdDesc(Question.REVIEW_PENDING, user.getSchool().getId());
    }

    @PostMapping("/{id}/approve-ajax")
    public ResponseEntity<?> approveAjax(@PathVariable("id") Integer id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Question question = questionService.findById(id);
        if (question == null) {
            return ResponseEntity.status(404).body(Map.of("success", false, "message", "Không tìm thấy câu hỏi."));
        }
        if (!canReview(auth, question)) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "Bạn không có quyền duyệt câu hỏi này."));
        }
        question.setReviewStatus(Question.REVIEW_APPROVED);
        questionService.save(question);
        return ResponseEntity.ok(Map.of("success", true, "quesId", id, "message", "Đã duyệt câu hỏi thành công."));
    }

    @PostMapping("/{id}/reject-ajax")
    public ResponseEntity<?> rejectAjax(@PathVariable("id") Integer id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Question question = questionService.findById(id);
        if (question == null) {
            return ResponseEntity.status(404).body(Map.of("success", false, "message", "Không tìm thấy câu hỏi."));
        }
        if (!canReview(auth, question)) {
            return ResponseEntity.status(403).body(Map.of("success", false, "message", "Bạn không có quyền từ chối câu hỏi này."));
        }
        question.setStatus(0);
        question.setReviewStatus("REJECTED");
        questionService.save(question);
        return ResponseEntity.ok(Map.of("success", true, "quesId", id, "message", "Đã từ chối/ẩn câu hỏi."));
    }

    @PostMapping("/bulk-approve")
    public ResponseEntity<?> bulkApprove(@RequestBody Map<String, List<Integer>> payload) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        List<Integer> ids = payload != null ? payload.get("questionIds") : null;
        if (ids == null || ids.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Vui lòng chọn ít nhất 1 câu hỏi để duyệt."));
        }
        int approvedCount = 0;
        for (Integer id : ids) {
            Question question = questionService.findById(id);
            if (question != null && canReview(auth, question)) {
                question.setReviewStatus(Question.REVIEW_APPROVED);
                questionService.save(question);
                approvedCount++;
            }
        }
        return ResponseEntity.ok(Map.of("success", true, "count", approvedCount, "message", "Đã duyệt thành công " + approvedCount + " câu hỏi."));
    }

    @PostMapping("/bulk-reject")
    public ResponseEntity<?> bulkReject(@RequestBody Map<String, List<Integer>> payload) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        List<Integer> ids = payload != null ? payload.get("questionIds") : null;
        if (ids == null || ids.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Vui lòng chọn ít nhất 1 câu hỏi để từ chối."));
        }
        int rejectedCount = 0;
        for (Integer id : ids) {
            Question question = questionService.findById(id);
            if (question != null && canReview(auth, question)) {
                question.setStatus(0);
                question.setReviewStatus("REJECTED");
                questionService.save(question);
                rejectedCount++;
            }
        }
        return ResponseEntity.ok(Map.of("success", true, "count", rejectedCount, "message", "Đã từ chối/ẩn " + rejectedCount + " câu hỏi."));
    }

    @PostMapping("/approve-all-by-subject")
    public ResponseEntity<?> approveAllBySubject(@RequestBody Map<String, String> payload) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String subjectName = payload != null ? payload.get("subjectName") : null;
        if (subjectName == null || subjectName.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Môn học không hợp lệ."));
        }
        List<Question> pending = pendingQuestions(auth);
        int approvedCount = 0;
        for (Question q : pending) {
            boolean match = "ALL".equalsIgnoreCase(subjectName)
                    || subjectName.trim().equalsIgnoreCase(q.getEffectiveSubjectName().trim());
            if (match && canReview(auth, q)) {
                q.setReviewStatus(Question.REVIEW_APPROVED);
                questionService.save(q);
                approvedCount++;
            }
        }
        String label = "ALL".equalsIgnoreCase(subjectName) ? "tất cả các môn" : ("môn " + subjectName);
        return ResponseEntity.ok(Map.of("success", true, "count", approvedCount, "message", "Đã duyệt toàn bộ " + approvedCount + " câu hỏi của " + label + "."));
    }
}
