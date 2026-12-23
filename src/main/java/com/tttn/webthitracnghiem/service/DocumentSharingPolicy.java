package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.ClassSubjectAssignment;
import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.model.SharedDocument.Audience;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class DocumentSharingPolicy {
    private final ClassSubjectAssignmentRepository assignments;
    private final StudentTrackingClassRepository classes;

    public DocumentSharingPolicy(ClassSubjectAssignmentRepository assignments, StudentTrackingClassRepository classes) {
        this.assignments = assignments;
        this.classes = classes;
    }

    public Options options(User teacher) {
        requireTeacher(teacher);
        Integer schoolId = teacher.getSchool().getId();
        List<StudentTrackingClass> schoolClasses = classes.findBySchoolId(schoolId);
        List<ClassSubjectAssignment> eligible = assignments.findByTeacherId(teacher.getId()).stream()
                .filter(a -> active(a.getTrackingClass().getStatus()))
                .filter(a -> Objects.equals(schoolId, schoolId(a.getTrackingClass().getSchool())))
                .filter(a -> active(a.getSubject().getStatus()))
                .filter(a -> a.getSubject().getSchool() == null || Objects.equals(schoolId, schoolId(a.getSubject().getSchool())))
                .toList();
        List<Subject> subjects = eligible.stream().map(ClassSubjectAssignment::getSubject).distinct()
                .sorted(Comparator.comparing(Subject::getName)).toList();
        List<ClassOption> classOptions = eligible.stream().map(a -> new ClassOption(a.getSubject().getId(),
                a.getTrackingClass().getId(), a.getTrackingClass().getClassName(), a.getTrackingClass().getSchoolYear()))
                .filter(option -> option.schoolYear() != null && !option.schoolYear().isBlank())
                .sorted(Comparator.comparing(ClassOption::schoolYear).reversed().thenComparing(ClassOption::className))
                .toList();
        List<GradeOption> gradeOptions = subjects.stream().flatMap(subject -> {
            Set<Integer> assigned = classOptions.stream().filter(option -> option.subjectId().equals(subject.getId()))
                    .map(ClassOption::classId).collect(Collectors.toSet());
            return schoolClasses.stream()
                    .filter(c -> c.getGrade() != null && c.getSchoolYear() != null && !c.getSchoolYear().isBlank())
                    .collect(Collectors.groupingBy(c -> new GradeOption(subject.getId(), c.getGrade(), c.getSchoolYear())))
                    .entrySet().stream()
                    .filter(entry -> entry.getValue().stream().allMatch(c -> assigned.contains(c.getId())))
                    .map(java.util.Map.Entry::getKey);
        }).sorted(Comparator.comparing(GradeOption::schoolYear).reversed().thenComparing(GradeOption::grade)).toList();
        return new Options(subjects, classOptions, gradeOptions);
    }

    public Grant authorize(User teacher, Integer subjectId, Audience audience, String year, Integer grade,
                           Set<Integer> classIds) {
        Options options = options(teacher);
        Subject subject = options.subjects().stream().filter(item -> item.getId().equals(subjectId)).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Bạn chưa được phân công môn này tại trường."));
        return switch (audience) {
            case SCHOOL -> new Grant(subject, Set.of());
            case CLASSES -> {
                Set<Integer> assigned = options.classes().stream()
                        .filter(c -> c.subjectId().equals(subjectId) && Objects.equals(c.schoolYear(), year))
                        .map(ClassOption::classId).collect(Collectors.toSet());
                if (classIds.isEmpty() || !assigned.containsAll(classIds)) {
                    throw new AccessDeniedException("Chọn các lớp bạn dạy môn này trong cùng năm học.");
                }
                yield new Grant(subject, Set.copyOf(classIds));
            }
            case GRADE -> {
                if (!options.grades().contains(new GradeOption(subjectId, grade, year))) {
                    throw new AccessDeniedException("Bạn chỉ có thể đăng cả khối khi dạy môn này ở mọi lớp của khối.");
                }
                yield new Grant(subject, Set.of());
            }
        };
    }

    public static void requireTeacher(User user) {
        if (!hasRole(user, "ROLE_TEACHER") || schoolId(user.getSchool()) == null) {
            throw new AccessDeniedException("Chức năng dành cho giáo viên thuộc trường.");
        }
    }

    public static boolean hasRole(User user, String role) {
        return user != null && active(user.getStatus()) && user.getRoles() != null
                && user.getRoles().stream().anyMatch(item -> role.equals(item.getRoleName()));
    }

    public static boolean active(Integer status) { return status == null || status == 1; }

    public static Integer schoolId(School school) { return school == null ? null : school.getId(); }

    public record ClassOption(Integer subjectId, Integer classId, String className, String schoolYear) { }
    public record GradeOption(Integer subjectId, Integer grade, String schoolYear) { }
    public record Options(List<Subject> subjects, List<ClassOption> classes, List<GradeOption> grades) { }
    public record Grant(Subject subject, Set<Integer> classIds) { }
}
