package com.tttn.webthitracnghiem.quiz;

import com.tttn.webthitracnghiem.model.Classes;
import com.tttn.webthitracnghiem.model.Question;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.*;
import com.tttn.webthitracnghiem.service.DocumentSharingPolicy;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import javax.persistence.EntityManager;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.tttn.webthitracnghiem.quiz.QuizData.*;

@Service
@Transactional(readOnly = true)
class QuizAuthorService {
    private final ClassroomQuizRepository quizzes;
    private final ClassroomQuizRoundRepository rounds;
    private final UserRepository users;
    private final StudentTrackingClassRepository classes;
    private final TrackedStudentRepository roster;
    private final SubjectRepository subjects;
    private final ClassesRepository grades;
    private final QuestionRepository questions;
    private final EntityManager database;
    private final SecureRandom codes = new SecureRandom();

    QuizAuthorService(ClassroomQuizRepository quizzes, ClassroomQuizRoundRepository rounds, UserRepository users,
                      StudentTrackingClassRepository classes, TrackedStudentRepository roster, SubjectRepository subjects,
                      QuestionRepository questions, ClassesRepository grades, EntityManager database) {
        this.quizzes = quizzes;
        this.rounds = rounds;
        this.users = users;
        this.classes = classes;
        this.roster = roster;
        this.subjects = subjects;
        this.questions = questions;
        this.grades = grades;
        this.database = database;
    }

    record Choice(int id, String label) { }
    record ClassroomChoice(int id, String label, Integer grade) { }
    record GradeChoice(int id, String label, int grade) { }
    record Summary(int id, String title, int subjectId, int count, Integer gradeId, QuizRules.Mode mode, int questionSeconds) { }
    record History(String code, String title, QuizRules.Mode mode, QuizRules.Phase phase, long opened) { }
    record DraftItem(Integer bankId, String prompt, List<String> choices, Integer correct, boolean hasImage, boolean aiGenerated) { }
    record AiScope(String subject, int grade) { }
    record DraftInput(Integer id, String title, Integer subjectId, List<DraftItem> questions, Integer gradeId,
                      QuizRules.Mode mode, Integer questionSeconds) { }
    record Draft(int id, String title, int subjectId, List<DraftItem> questions, Integer gradeId,
                 QuizRules.Mode mode, int questionSeconds) { }
    record OpenInput(Integer quizId, QuizRules.Mode mode, List<Integer> classes, Integer questionSeconds) { }
    record SaveAndOpenInput(DraftInput draft, List<Integer> classes) { }
    record Bank(List<DraftItem> questions, boolean next) { }

    public Map<String, Object> dashboard(String owner) {
        int school = school(owner);
        var drafts = quizzes.list(owner).stream()
                .map(row -> new Summary((int) row[0], (String) row[1], (int) row[2], (int) row[3],
                        (Integer) row[4], (QuizRules.Mode) row[5], secondsOrDefault((Integer) row[6]))).toList();
        var history = rounds.list(owner).stream().map(row -> new History((String) row[0], (String) row[1],
                (QuizRules.Mode) row[2], (QuizRules.Phase) row[3], (long) row[4])).toList();
        var classChoices = teacherClasses(owner, school).stream()
                .map(c -> new ClassroomChoice(c.getId(), classLabel(c), c.getGrade())).toList();
        var gradeChoices = grades.findAll(org.springframework.data.domain.Sort.by("grade")).stream()
                .filter(g -> g.getGrade() != null).map(g -> new GradeChoice(g.getId(), g.getDisplayName(), g.getGrade())).toList();
        var subjectChoices = subjects.findBySchoolIdOrGlobal(school).stream().map(s -> new Choice(s.getId(), s.getName())).toList();
        return Map.of("quizzes", drafts, "rounds", history, "classes", classChoices, "subjects", subjectChoices, "grades", gradeChoices,
                "defaultQuestionSeconds", QuizRules.DEFAULT_SECONDS);
    }

    public Draft draft(String owner, int id) {
        ClassroomQuiz quiz = ownedQuiz(owner, id, school(owner));
        return new Draft(id, quiz.title, quiz.subjectId, items(quiz.questions).stream().map(QuizAuthorService::draftItem).toList(),
                quiz.gradeId, quiz.preferredMode, secondsOrDefault(quiz.questionSeconds));
    }

    public Bank bank(String owner, int subjectId, Integer gradeId, Integer classroomId, String term, int page) {
        int school = school(owner);
        validateSubject(subjectId, school);
        String query = term == null ? "" : term.strip();
        if (query.length() > 120 || page < 0 || page > 200) throw invalid("Tìm kiếm không hợp lệ.");
        Classes grade = resolveGrade(gradeId);
        if (classroomId != null && (grade == null || teacherClasses(owner, school).stream().noneMatch(c ->
                c.getId().equals(classroomId) && grade.getGrade().equals(c.getGrade())))) {
            throw forbidden("Hãy chọn lớp bạn phụ trách thuộc khối của Quiz.");
        }
        var result = questions.findQuizBank(subjectId, grade == null ? null : grade.getGrade(), query, school, PageRequest.of(page, 20));
        var visible = result.stream().filter(q -> canUse(q, subjectId, school)).map(q -> new DraftItem(q.getQuesId(),
                plain(q.getTitle()), java.util.Arrays.asList(q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD())
                .stream().map(QuizAuthorService::plain).toList(), q.getAns() - 1, q.hasFigure(), false)).toList();
        return new Bank(visible, result.hasNext());
    }

    public String bankImage(String owner, int subjectId, int id) {
        int school = school(owner);
        validateSubject(subjectId, school);
        return questions.findById(id).filter(q -> canUse(q, subjectId, school) && q.hasFigure())
                .map(Question::getFigureDataUrl).orElseThrow(() -> missing("Không tìm thấy hình."));
    }

    public AiScope aiScope(String owner, Integer subjectId, Integer gradeId) {
        int school = school(owner);
        Subject subject = validateSubject(positive(subjectId, "môn học"), school);
        Classes grade = resolveGrade(positive(gradeId, "khối"));
        return new AiScope(subject.getName(), grade.getGrade());
    }

    @Transactional
    public Draft save(String owner, DraftInput input) {
        if (input == null || input.questions() == null || input.questions().size() > 40
                || input.questions().stream().anyMatch(Objects::isNull)) throw invalid("Mỗi Quiz có tối đa 40 câu hỏi.");
        int school = school(owner);
        int subject = positive(input.subjectId(), "môn học");
        validateSubject(subject, school);
        var quiz = input.id() == null ? new ClassroomQuiz() : ownedQuiz(owner, input.id(), school);
        Classes grade = resolveGrade(input.gradeId() == null ? quiz.gradeId : input.gradeId());
        var items = input.questions().stream().map(item -> snapshot(item, subject, school, grade)).toList();
        String content = encode(items);
        if (content.length() > 8_000_000) throw invalid("Tổng dung lượng hình của Quiz quá lớn.");
        quiz.ownerId = owner;
        quiz.schoolId = school;
        quiz.subjectId = subject;
        quiz.gradeId = grade == null ? null : grade.getId();
        if (input.questionSeconds() != null) quiz.questionSeconds = QuizRules.validateSeconds(input.questionSeconds());
        if (input.mode() != null) quiz.preferredMode = input.mode();
        quiz.title = required(input.title(), 160, "Tên Quiz");
        quiz.questions = content;
        quiz.questionCount = items.size();
        quiz.updatedAt = System.currentTimeMillis();
        quizzes.save(quiz);
        return new Draft(quiz.id, quiz.title, quiz.subjectId, items.stream().map(QuizAuthorService::draftItem)
                .toList(), quiz.gradeId, quiz.preferredMode, secondsOrDefault(quiz.questionSeconds));
    }

    @Transactional
    public String saveAndOpen(String owner, SaveAndOpenInput input) {
        if (input == null || input.draft() == null || input.draft().gradeId() == null || input.draft().mode() == null) {
            throw invalid("Hãy chọn khối và cách chơi.");
        }
        var saved = save(owner, input.draft());
        return open(owner, new OpenInput(saved.id(), saved.mode(), input.classes(), saved.questionSeconds()));
    }

    @Transactional
    public String open(String owner, OpenInput input) {
        if (input == null || input.mode() == null || input.classes() == null || input.classes().isEmpty()
                || input.classes().size() > 20) throw invalid("Hãy chọn chế độ và lớp tham gia.");
        int school = school(owner);
        var quiz = ownedQuiz(owner, positive(input.quizId(), "Quiz"), school);
        if (quiz.questionCount < 1) throw invalid("Quiz cần ít nhất một câu hỏi để mở lượt.");
        var requested = input.classes().stream().distinct().toList();
        var selected = teacherClasses(owner, school).stream().filter(c -> requested.contains(c.getId())).toList();
        if (selected.size() != requested.size()) throw forbidden("Bạn chỉ có thể mở Quiz cho các lớp mình phụ trách.");
        Classes grade = resolveGrade(quiz.gradeId);
        if (grade != null && selected.stream().anyMatch(c -> !grade.getGrade().equals(c.getGrade()))) {
            throw invalid("Lớp tham gia phải thuộc khối đã chọn.");
        }
        var groups = selected.stream().map(c -> new Group(c.getId(), classLabel(c), roster(c.getId()))).toList();
        var round = new ClassroomQuizRound();
        do {
            round.code = Integer.toString(10_000_000 + codes.nextInt(90_000_000));
        } while (rounds.existsById(round.code));
        round.ownerId = owner;
        round.schoolId = school;
        round.quizId = quiz.id;
        round.title = quiz.title;
        round.questions = quiz.questions;
        round.groups = encode(groups);
        round.mode = input.mode();
        round.questionSeconds = input.questionSeconds() == null ? secondsOrDefault(quiz.questionSeconds)
                : QuizRules.validateSeconds(input.questionSeconds());
        round.phase = input.mode() == QuizRules.Mode.LIVE ? QuizRules.Phase.WAITING : QuizRules.Phase.RUNNING;
        round.currentIndex = -1;
        round.openedAt = System.currentTimeMillis();
        database.persist(round);
        return round.code;
    }

    private static int secondsOrDefault(Integer seconds) {
        return seconds == null ? QuizRules.DEFAULT_SECONDS : seconds;
    }

    private Item snapshot(DraftItem item, int subject, int school, Classes grade) {
        if (item.bankId() != null) {
            var q = questions.findById(item.bankId()).filter(candidate -> canUse(candidate, subject, school))
                    .filter(candidate -> grade == null || (candidate.getEffectiveClasses() != null
                            && grade.getGrade().equals(candidate.getEffectiveClasses().getGrade())))
                    .orElseThrow(() -> invalid("Có câu hỏi trong ngân hàng không còn phù hợp với môn hoặc khối đã chọn."));
            return checked(q.getQuesId(), plain(q.getTitle()),
                    java.util.Arrays.asList(q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD())
                    .stream().map(QuizAuthorService::plain).toList(), q.getAns() - 1, storeImage(q.getFigureDataUrl()), false);
        }
        return checked(null, item.prompt(), item.choices(), item.correct(), null, item.aiGenerated());
    }

    private static DraftItem draftItem(Item item) {
        return new DraftItem(item.bankId(), item.prompt(), item.choices(), item.correct(), item.image() != null, item.aiGenerated());
    }

    private Classes resolveGrade(Integer id) {
        if (id == null) return null;
        return grades.findById(id).filter(g -> g.getGrade() != null)
                .orElseThrow(() -> invalid("Khối đã chọn không hợp lệ."));
    }

    private String storeImage(String image) {
        if (image == null) return null;
        String id;
        try {
            id = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(image.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
        database.createNativeQuery("insert ignore into classroom_quiz_image (id, data_url) values (:id, :image)")
                .setParameter("id", id).setParameter("image", image).executeUpdate();
        return id;
    }

    private static Item checked(Integer id, String prompt, List<String> choices, Integer correct, String image, boolean aiGenerated) {
        if (choices == null || choices.size() != 4 || correct == null || correct < 0 || correct > 3) {
            throw invalid("Mỗi câu cần bốn phương án và một đáp án đúng.");
        }
        var clean = choices.stream().map(choice -> required(choice, 1200, "Phương án")).toList();
        if (aiGenerated && !QuizAiService.distinctChoices(clean)) throw invalid("Bốn phương án của câu AI phải khác nhau.");
        return new Item(id, required(prompt, 4000, "Nội dung câu hỏi"), clean, correct, image, aiGenerated);
    }

    private static boolean canUse(Question q, int subject, int school) {
        if (!q.isActive() || !q.isApproved() || !q.isMultipleChoice() || q.getAns() < 1 || q.getAns() > 4) return false;
        Subject effective = q.getEffectiveSubject();
        return effective != null && effective.getId().equals(subject)
                && (!Boolean.FALSE.equals(q.getIsPublic()) || (q.getSchool() != null && q.getSchool().getId().equals(school)))
                && java.util.Arrays.asList(q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD())
                        .stream().allMatch(option -> !plain(option).isBlank());
    }

    private Subject validateSubject(int subject, int school) {
        return subjects.findById(subject).filter(s -> !Integer.valueOf(0).equals(s.getStatus()))
                .filter(s -> s.getSchool() == null || s.getSchool().getId().equals(school))
                .orElseThrow(() -> forbidden("Môn học không thuộc phạm vi của trường."));
    }

    private ClassroomQuiz ownedQuiz(String owner, int id, int school) {
        return quizzes.findById(id).filter(q -> q.ownerId.equals(owner) && q.schoolId.equals(school))
                .orElseThrow(() -> missing("Không tìm thấy Quiz."));
    }

    private int school(String owner) {
        User teacher = users.findById(owner).filter(u -> DocumentSharingPolicy.hasRole(u, "ROLE_TEACHER"))
                .orElseThrow(() -> forbidden("Chức năng này dành cho giáo viên."));
        if (teacher.getSchool() == null) throw forbidden("Tài khoản giáo viên chưa thuộc trường.");
        return teacher.getSchool().getId();
    }

    private List<StudentTrackingClass> teacherClasses(String teacher, int school) {
        return classes.findClassesByTeacherInvolved(teacher).stream()
                .filter(c -> c.getSchool() != null && c.getSchool().getId().equals(school)).toList();
    }

    private long roster(int classId) {
        long listed = roster.findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId).size();
        long accounts = database.createQuery("select count(distinct u.id) from User u join u.roles r where "
                + "u.trackingClass.id = :classId and (u.status is null or u.status = 1) and r.roleName = 'ROLE_USER'", Long.class)
                .setParameter("classId", classId).getSingleResult();
        return Math.max(listed, accounts);
    }

    private static String classLabel(StudentTrackingClass c) { return c.getClassName() + " · " + c.getSchoolYear(); }

    private static String plain(String text) {
        if (text == null) return "";
        return HtmlUtils.htmlUnescape(text.replaceAll("(?i)<(?:br\\s*/?|/p)\\s*>", "\n")
                .replaceAll("(?i)</?(?:p|div|span|b|strong|em|i|sup|sub|ul|ol|li)\\b[^>]*>", "")).strip();
    }
}
