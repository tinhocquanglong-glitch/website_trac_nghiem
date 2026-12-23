package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.Chapter;
import com.tttn.webthitracnghiem.model.Classes;
import com.tttn.webthitracnghiem.model.Lesson;
import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.model.SubjectClasses;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassesRepository;
import com.tttn.webthitracnghiem.repository.ExamRepository;
import com.tttn.webthitracnghiem.repository.QuestionRepository;
import com.tttn.webthitracnghiem.repository.LessonMaterialRepository;
import com.tttn.webthitracnghiem.repository.SchoolRepository;
import com.tttn.webthitracnghiem.repository.SubjectClassRepository;
import com.tttn.webthitracnghiem.service.CurriculumService;
import com.tttn.webthitracnghiem.service.ILessonPlanService;
import com.tttn.webthitracnghiem.service.IUserService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Curriculum editor: one subject-grade at a time, for the viewer's school (or the shared curriculum for admin). */
@Controller
@RequestMapping("/curriculum")
public class CurriculumController {
    private final CurriculumService curriculumService;
    private final SubjectClassRepository subjectClassRepository;
    private final SchoolRepository schoolRepository;
    private final QuestionRepository questionRepository;
    private final ExamRepository examRepository;
    private final ILessonPlanService lessonPlanService;
    private final IUserService userService;
    private final LessonMaterialRepository lessonMaterialRepository;
    private final ClassesRepository classesRepository;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder passwordEncoder;

    public CurriculumController(CurriculumService curriculumService,
                                SubjectClassRepository subjectClassRepository,
                                SchoolRepository schoolRepository,
                                QuestionRepository questionRepository,
                                ExamRepository examRepository,
                                ILessonPlanService lessonPlanService,
                                IUserService userService,
                                LessonMaterialRepository lessonMaterialRepository,
                                ClassesRepository classesRepository) {
        this.curriculumService = curriculumService;
        this.subjectClassRepository = subjectClassRepository;
        this.schoolRepository = schoolRepository;
        this.questionRepository = questionRepository;
        this.examRepository = examRepository;
        this.lessonPlanService = lessonPlanService;
        this.userService = userService;
        this.lessonMaterialRepository = lessonMaterialRepository;
        this.classesRepository = classesRepository;
    }

    @GetMapping({"", "/"})
    public String index(@RequestParam(required = false) Integer gradeId,
                        @RequestParam(required = false) Integer subjectId,
                        @RequestParam(required = false) Integer schoolId,
                        Model model) {
        User user = currentUser();
        boolean admin = isAdmin();
        Integer targetSchoolId = admin ? schoolId : curriculumService.schoolIdOf(user);
        List<Classes> grades = findCurriculumGrades(user, admin, targetSchoolId);
        Classes grade = null;
        if (gradeId != null) {
            grade = classesRepository.findById(gradeId).orElse(null);
            if (grade != null && !grades.contains(grade)) {
                grades = new ArrayList<>(grades);
                grades.add(grade);
                grades.sort(Comparator.comparing(Classes::getGrade));
            }
        }
        List<SubjectClasses> subjectClasses;
        if (grade == null) {
            subjectClasses = List.of();
        } else if (admin && targetSchoolId == null) {
            subjectClasses = subjectClassRepository.findByClassId(grade.getId()).stream()
                    .filter(item -> item.getSubject() != null && !item.getSubject().isDeleted())
                    .sorted(Comparator.comparing(item -> item.getSubject().getName(),
                            Comparator.nullsLast(String::compareToIgnoreCase)))
                    .collect(Collectors.toList());
        } else {
            List<SubjectClasses> rawList = subjectClassRepository.findByClassIdAndSchoolOrGlobal(grade.getId(), targetSchoolId);
            Map<Integer, SubjectClasses> map = new LinkedHashMap<>();
            for (SubjectClasses sc : rawList) {
                if (sc.getSubject() != null && !sc.getSubject().isDeleted() && sc.getSchool() == null) {
                    map.put(sc.getSubject().getId(), sc);
                }
            }
            for (SubjectClasses sc : rawList) {
                if (sc.getSubject() != null && !sc.getSubject().isDeleted() && sc.getSchool() != null && Objects.equals(sc.getSchool().getId(), targetSchoolId)) {
                    map.put(sc.getSubject().getId(), sc);
                }
            }
            subjectClasses = map.values().stream()
                    .sorted(Comparator.comparing(item -> item.getSubject().getName(),
                            Comparator.nullsLast(String::compareToIgnoreCase)))
                    .collect(Collectors.toList());
        }
        SubjectClasses selected = subjectClasses.stream()
                .filter(item -> subjectId != null && item.getSubject().getId() == subjectId)
                .findFirst().orElse(null);

        model.addAttribute("grades", grades);
        model.addAttribute("gradeId", grade == null ? null : grade.getId());
        model.addAttribute("subjectClasses", subjectClasses);
        model.addAttribute("subjectId", selected == null ? null : selected.getSubject().getId());
        boolean schoolAdmin = isSchoolAdmin();
        model.addAttribute("isAdmin", admin);
        model.addAttribute("isSchoolAdmin", schoolAdmin);
        model.addAttribute("canDeleteCurriculum", admin || schoolAdmin);
        model.addAttribute("schools", admin ? schoolRepository.findAllByActiveTrueOrderByNameAsc() : List.of());
        model.addAttribute("schoolId", targetSchoolId);
        School targetSchool = targetSchoolId == null ? null : schoolRepository.findById(targetSchoolId).orElse(null);
        model.addAttribute("schoolName", targetSchool == null ? "Chương trình chung" : targetSchool.getName());

        if (selected != null) {
            boolean canEdit = curriculumService.canEdit(user, targetSchoolId, selected);
            boolean ownCopy = targetSchoolId == null || curriculumService.hasOwnCopy(targetSchoolId, selected);
            // Readers never trigger a copy; the first edit (or attaching content) does.
            List<Chapter> chapters = canEdit && targetSchoolId != null
                    ? curriculumService.schoolChapters(targetSchoolId, selected)
                    : curriculumService.readChapters(targetSchoolId, selected);
            List<ChapterNode> tree = new ArrayList<>();
            for (Chapter chapter : chapters) {
                List<LessonNode> lessons = curriculumService.lessonsOf(chapter).stream()
                        .map(lesson -> new LessonNode(lesson, questionRepository.countByLesson_Id(lesson.getId()),
                                examRepository.countCoveringLesson(lesson.getId()),
                                lessonMaterialRepository.countByLessonIdActive(lesson.getId()),
                                curriculumService.deleteBlocker(lesson)))
                        .collect(Collectors.toList());
                tree.add(new ChapterNode(chapter, lessons));
            }
            model.addAttribute("selected", selected);
            model.addAttribute("tree", tree);
            model.addAttribute("canEdit", canEdit);
            model.addAttribute("usingShared", targetSchoolId != null && !ownCopy && !canEdit);
        }
        return "curriculum/index";
    }

    @PostMapping("/chapters")
    public String addChapter(@RequestParam int subjectClassId, @RequestParam(required = false) Integer schoolId,
                             @RequestParam String name, RedirectAttributes ra) {
        SubjectClasses subjectClass = subjectClassRepository.findById(subjectClassId).orElse(null);
        if (subjectClass == null) {
            ra.addFlashAttribute("error", "Không tìm thấy môn học của khối này.");
            return "redirect:/curriculum";
        }
        Integer targetSchoolId = isAdmin() ? schoolId : curriculumService.schoolIdOf(currentUser());
        return run(ra, subjectClass, targetSchoolId, "Đã thêm chủ đề.",
                () -> curriculumService.addChapter(currentUser(), targetSchoolId, subjectClass, name));
    }

    @PostMapping("/chapters/{id}/rename")
    public String renameChapter(@PathVariable int id, @RequestParam String name, @RequestParam int subjectClassId,
                                @RequestParam(required = false) Integer schoolId, RedirectAttributes ra) {
        return run(ra, subjectClassId, schoolId, "Đã đổi tên chủ đề.",
                () -> curriculumService.renameChapter(currentUser(), id, name));
    }

    @PostMapping("/chapters/{id}/move")
    public String moveChapter(@PathVariable int id, @RequestParam int direction, @RequestParam int subjectClassId,
                              @RequestParam(required = false) Integer schoolId, RedirectAttributes ra) {
        return run(ra, subjectClassId, schoolId, null,
                () -> curriculumService.moveChapter(currentUser(), id, direction));
    }

    @PostMapping("/chapters/{id}/delete")
    public String deleteChapter(@PathVariable int id, @RequestParam int subjectClassId,
                                @RequestParam(required = false) Integer schoolId,
                                @RequestParam(value = "password", required = false) String password,
                                RedirectAttributes ra) {
        User user = currentUser();
        if (user == null) {
            ra.addFlashAttribute("error", "Vui lòng đăng nhập để thực hiện thao tác này!");
            return "redirect:/login";
        }
        if (!isAdmin() && !isSchoolAdmin()) {
            ra.addFlashAttribute("error", "Chỉ Quản trị viên hệ thống hoặc Hiệu trưởng mới có quyền xóa chủ đề trong chương trình học!");
            SubjectClasses subjectClass = subjectClassRepository.findById(subjectClassId).orElse(null);
            return run(ra, subjectClass, isAdmin() ? schoolId : null, null, () -> {});
        }
        if (password != null && !password.trim().isEmpty()) {
            org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder = (passwordEncoder != null) ? passwordEncoder : new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
            if (!encoder.matches(password.trim(), user.getPassWord())) {
                ra.addFlashAttribute("error", "Mật khẩu xác nhận không chính xác! Không thể xóa chủ đề.");
                SubjectClasses subjectClass = subjectClassRepository.findById(subjectClassId).orElse(null);
                return run(ra, subjectClass, isAdmin() ? schoolId : null, null, () -> {});
            }
        }
        return run(ra, subjectClassId, schoolId, "Đã xóa chủ đề.",
                () -> curriculumService.deleteChapter(currentUser(), id));
    }

    @PostMapping("/chapters/{id}/lessons")
    public String addLesson(@PathVariable int id, @RequestParam String name, @RequestParam int subjectClassId,
                            @RequestParam(required = false) Integer schoolId, RedirectAttributes ra) {
        return run(ra, subjectClassId, schoolId, "Đã thêm bài.",
                () -> curriculumService.addLesson(currentUser(), id, name));
    }

    @PostMapping("/lessons/{id}/rename")
    public String renameLesson(@PathVariable int id, @RequestParam String name, @RequestParam int subjectClassId,
                               @RequestParam(required = false) Integer schoolId, RedirectAttributes ra) {
        return run(ra, subjectClassId, schoolId, "Đã đổi tên bài.",
                () -> curriculumService.renameLesson(currentUser(), id, name));
    }

    @PostMapping("/lessons/{id}/move")
    public String moveLesson(@PathVariable int id, @RequestParam int direction, @RequestParam int subjectClassId,
                             @RequestParam(required = false) Integer schoolId, RedirectAttributes ra) {
        return run(ra, subjectClassId, schoolId, null,
                () -> curriculumService.moveLesson(currentUser(), id, direction));
    }

    @PostMapping("/lessons/{id}/delete")
    public String deleteLesson(@PathVariable int id, @RequestParam int subjectClassId,
                               @RequestParam(required = false) Integer schoolId,
                               @RequestParam(value = "password", required = false) String password,
                               RedirectAttributes ra) {
        User user = currentUser();
        if (user == null) {
            ra.addFlashAttribute("error", "Vui lòng đăng nhập để thực hiện thao tác này!");
            return "redirect:/login";
        }
        if (!isAdmin() && !isSchoolAdmin()) {
            ra.addFlashAttribute("error", "Chỉ Quản trị viên hệ thống hoặc Hiệu trưởng mới có quyền xóa bài học trong chương trình học!");
            SubjectClasses subjectClass = subjectClassRepository.findById(subjectClassId).orElse(null);
            return run(ra, subjectClass, isAdmin() ? schoolId : null, null, () -> {});
        }
        if (password != null && !password.trim().isEmpty()) {
            org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder = (passwordEncoder != null) ? passwordEncoder : new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
            if (!encoder.matches(password.trim(), user.getPassWord())) {
                ra.addFlashAttribute("error", "Mật khẩu xác nhận không chính xác! Không thể xóa bài học.");
                SubjectClasses subjectClass = subjectClassRepository.findById(subjectClassId).orElse(null);
                return run(ra, subjectClass, isAdmin() ? schoolId : null, null, () -> {});
            }
        }
        return run(ra, subjectClassId, schoolId, "Đã xóa bài.",
                () -> curriculumService.deleteLesson(currentUser(), id));
    }

    private String run(RedirectAttributes ra, int subjectClassId, Integer schoolId, String message, Runnable action) {
        SubjectClasses subjectClass = subjectClassRepository.findById(subjectClassId).orElse(null);
        return run(ra, subjectClass, isAdmin() ? schoolId : null, message, action);
    }

    private String run(RedirectAttributes ra, SubjectClasses subjectClass, Integer schoolId, String message, Runnable action) {
        try {
            action.run();
            if (message != null) {
                ra.addFlashAttribute("message", message);
            }
        } catch (SecurityException | IllegalArgumentException | IllegalStateException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            ra.addFlashAttribute("error", "Không thể xóa: Dữ liệu bài học/chủ đề này đang có ràng buộc liên kết trong hệ thống (câu hỏi, đề thi hoặc tài liệu). Vui lòng gỡ bỏ các liên kết trước.");
        } catch (Exception ex) {
            ra.addFlashAttribute("error", "Không thể thực hiện thao tác: " + (ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName()));
        }
        if (subjectClass == null) {
            return "redirect:/curriculum";
        }
        UriComponentsBuilder target = UriComponentsBuilder.fromPath("/curriculum")
                .queryParam("gradeId", subjectClass.getClasses().getId())
                .queryParam("subjectId", subjectClass.getSubject().getId());
        if (schoolId != null && isAdmin()) {
            target.queryParam("schoolId", schoolId);
        }
        return "redirect:" + target.toUriString();
    }

    private List<Classes> findCurriculumGrades(User user, boolean admin, Integer targetSchoolId) {
        List<Classes> allClasses = classesRepository.findAll().stream()
                .filter(item -> item.getGrade() != null)
                .sorted(Comparator.comparing(Classes::getGrade))
                .collect(Collectors.toList());
        if (admin && targetSchoolId == null) {
            return allClasses;
        }
        School school = targetSchoolId == null ? null : schoolRepository.findById(targetSchoolId).orElse(null);
        if (school != null && school.getSchoolLevel() != null) {
            int level = school.getSchoolLevel();
            int minG = (level == 1) ? 1 : (level == 2) ? 6 : (level == 3) ? 10 : 1;
            int maxG = (level == 1) ? 5 : (level == 2) ? 9 : (level == 3) ? 12 : 12;
            return allClasses.stream()
                    .filter(c -> c.getGrade() >= minG && c.getGrade() <= maxG)
                    .collect(Collectors.toList());
        }
        return allClasses;
    }

    private User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : userService.findById(auth.getName());
    }

    private boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private boolean isSchoolAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));
    }

    // Plain getters (not records) so Thymeleaf's SpEL can read them as properties.
    public static class ChapterNode {
        private final Chapter chapter;
        private final List<LessonNode> lessons;

        public ChapterNode(Chapter chapter, List<LessonNode> lessons) {
            this.chapter = chapter;
            this.lessons = lessons;
        }

        public Chapter getChapter() { return chapter; }
        public List<LessonNode> getLessons() { return lessons; }
    }

    public static class LessonNode {
        private final Lesson lesson;
        private final long questionCount;
        private final long examCount;
        private final long materialCount;
        private final String blocker;

        public LessonNode(Lesson lesson, long questionCount, long examCount) {
            this(lesson, questionCount, examCount, 0L, null);
        }

        public LessonNode(Lesson lesson, long questionCount, long examCount, long materialCount) {
            this(lesson, questionCount, examCount, materialCount, null);
        }

        public LessonNode(Lesson lesson, long questionCount, long examCount, long materialCount, String blocker) {
            this.lesson = lesson;
            this.questionCount = questionCount;
            this.examCount = examCount;
            this.materialCount = materialCount;
            this.blocker = blocker;
        }

        public Lesson getLesson() { return lesson; }
        public long getQuestionCount() { return questionCount; }
        public long getExamCount() { return examCount; }
        public long getMaterialCount() { return materialCount; }
        public String getBlocker() { return blocker; }
        public boolean isCanDelete() { return blocker == null; }
    }
}
