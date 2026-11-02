import re

# 1. Patch Question.java
question_path = 'src/main/java/com/tttn/webthitracnghiem/model/Question.java'
with open(question_path, 'r', encoding='utf-8') as f:
    content = f.read()

new_methods = '''    public Subject getEffectiveSubject() {
        if (this.subject != null) return this.subject;
        if (this.lessonPlanLesson != null && this.lessonPlanLesson.getChapter() != null
                && this.lessonPlanLesson.getChapter().getLessonPlan() != null) {
            return this.lessonPlanLesson.getChapter().getLessonPlan().getSubject();
        }
        if (this.lesson != null && this.lesson.getChapter() != null
                && this.lesson.getChapter().getSubjectClasses() != null) {
            return this.lesson.getChapter().getSubjectClasses().getSubject();
        }
        return null;
    }

    public String getEffectiveSubjectName() {
        Subject s = getEffectiveSubject();
        return s != null ? s.getName() : "";
    }

    public Classes getEffectiveClasses() {
        if (this.classes != null) return this.classes;
        if (this.lessonPlanLesson != null && this.lessonPlanLesson.getChapter() != null
                && this.lessonPlanLesson.getChapter().getLessonPlan() != null) {
            return this.lessonPlanLesson.getChapter().getLessonPlan().getGrade();
        }
        if (this.lesson != null && this.lesson.getChapter() != null
                && this.lesson.getChapter().getSubjectClasses() != null) {
            return this.lesson.getChapter().getSubjectClasses().getClasses();
        }
        return null;
    }

    public String getEffectiveClassesDisplayName() {
        Classes c = getEffectiveClasses();
        return c != null ? c.getDisplayName() : "";
    }

    public Integer getEffectiveChapterId() {
        if (this.lessonPlanLesson != null && this.lessonPlanLesson.getChapter() != null) {
            return this.lessonPlanLesson.getChapter().getId();
        }
        if (this.lesson != null && this.lesson.getChapter() != null) {
            return this.lesson.getChapter().getId();
        }
        return null;
    }

    public Integer getEffectiveLessonId() {
        if (this.lessonPlanLesson != null) {
            return this.lessonPlanLesson.getId();
        }
        if (this.lesson != null) {
            return this.lesson.getId();
        }
        return null;
    }

    public String getEffectiveLessonName() {
        if (this.lessonPlanLesson != null) {
            return this.lessonPlanLesson.getName();
        }
        if (this.lesson != null) {
            return this.lesson.getNameLesson();
        }
        return "";
    }
}'''

if 'getEffectiveSubject' not in content:
    # replace the closing brace of Question class
    idx = content.rfind('}')
    content = content[:idx] + new_methods + '\n'
    with open(question_path, 'w', encoding='utf-8') as f:
        f.write(content)
    print("Question.java patched successfully")
else:
    print("Question.java already contains getEffectiveSubject")

# 2. Patch QuestionRepository.java
repo_path = 'src/main/java/com/tttn/webthitracnghiem/repository/QuestionRepository.java'
with open(repo_path, 'r', encoding='utf-8') as f:
    repo_content = f.read()

if 'left join fetch q.school' not in repo_content:
    old_q = 'left join fetch q.classes qclass'
    new_q = 'left join fetch q.classes qclass \\\n            + "left join fetch q.school qschool "'
    repo_content = repo_content.replace(old_q, 'left join fetch q.classes qclass "\n            + "left join fetch q.school qschool ')
    with open(repo_path, 'w', encoding='utf-8') as f:
        f.write(repo_content)
    print("QuestionRepository.java patched successfully")
else:
    print("QuestionRepository.java already contains fetch q.school")

# 3. Patch ExamController.java
controller_path = 'src/main/java/com/tttn/webthitracnghiem/controller/ExamController.java'
with open(controller_path, 'r', encoding='utf-8') as f:
    ctrl_content = f.read()

# Add import java.util.stream.Collectors if not present
if 'import java.util.stream.Collectors;' not in ctrl_content:
    ctrl_content = ctrl_content.replace('import java.util.*;', 'import java.util.*;\nimport java.util.stream.Collectors;')

# Add helper method getQuestionsForExam if not present
helper_method = '''    private List<Question> getQuestionsForExam(Exam exam, Authentication auth) {
        List<Question> questions = questionService.findAllWithContext();
        if (isTeacherOnly(auth)) {
            User user = getCurrentUser(auth);
            Integer schoolId = (user != null && user.getSchool() != null) ? user.getSchool().getId() : null;
            Set<Integer> examQuestionIds = (exam.getQuestions() != null)
                    ? exam.getQuestions().stream().map(Question::getQuesId).collect(Collectors.toSet())
                    : Collections.emptySet();
            questions = questions.stream()
                    .filter(q -> examQuestionIds.contains(q.getQuesId())
                            || Boolean.TRUE.equals(q.getIsPublic())
                            || (schoolId != null && q.getSchool() != null && schoolId.equals(q.getSchool().getId()))
                            || (q.getSchool() == null))
                    .collect(Collectors.toList());
        }
        return questions;
    }
'''

if 'getQuestionsForExam' not in ctrl_content:
    ctrl_content = ctrl_content.replace('private User getCurrentUser(Authentication auth) {', helper_method + '\n    private User getCurrentUser(Authentication auth) {')

# Patch editCustomExam questions
custom_old = '''            model.addAttribute("exam", exam);
            model.addAttribute("questions", questionService.findAllWithContext());
            model.addAttribute("selectedQuestions", selectedQuestions);'''
custom_new = '''            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            model.addAttribute("exam", exam);
            model.addAttribute("questions", getQuestionsForExam(exam, auth));
            model.addAttribute("selectedQuestions", selectedQuestions);'''
ctrl_content = ctrl_content.replace(custom_old, custom_new)

# Patch editExam logic
edit_old_pattern = re.compile(
    r'model\.addAttribute\("exam", exam\);\s*'
    r'model\.addAttribute\("subjects", subjects\);\s*'
    r'model\.addAttribute\("classes",\s*classesService\.\s*'
    r'findAllBySubject\(exam\.getLesson\(\)\.getChapter\(\)\.getSubjectClasses\(\)\.getClasses\(\)\.getId\(\)\)\);\s*'
    r'model\.addAttribute\("chapters", chapters\);\s*'
    r'model\.addAttribute\("lessons",\s*lessonService\.findByChapId\(exam\.getLesson\(\)\.getChapter\(\)\.getId\(\)\)\);',
    re.DOTALL
)

edit_new = '''        model.addAttribute("exam", exam);
        model.addAttribute("subjects", subjects);
        Integer subjectId = (exam.getLesson() != null && exam.getLesson().getChapter() != null
                && exam.getLesson().getChapter().getSubjectClasses() != null
                && exam.getLesson().getChapter().getSubjectClasses().getSubject() != null)
                ? exam.getLesson().getChapter().getSubjectClasses().getSubject().getId()
                : (exam.getSubject() != null ? exam.getSubject().getId() : null);
        if (subjectId != null) {
            model.addAttribute("classes", classesService.findAllBySubject(subjectId));
        } else {
            model.addAttribute("classes", classesService.findAll());
        }
        model.addAttribute("chapters", chapters);
        model.addAttribute("lessons", lessonService.findByChapId(exam.getLesson().getChapter().getId()));

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        List<Question> questions = getQuestionsForExam(exam, auth);
        model.addAttribute("questions", questions);

        List<Question> selectedQuestions = exam.getQuestions() == null
                ? Collections.emptyList()
                : new ArrayList<>(exam.getQuestions());
        model.addAttribute("selectedQuestions", selectedQuestions);
        model.addAttribute("selectedQuestionIds", selectedQuestions.stream()
                .map(Question::getQuesId)
                .collect(Collectors.toSet()));'''

ctrl_content = edit_old_pattern.sub(edit_new, ctrl_content)

with open(controller_path, 'w', encoding='utf-8') as f:
    f.write(ctrl_content)
print("ExamController.java patched successfully")
