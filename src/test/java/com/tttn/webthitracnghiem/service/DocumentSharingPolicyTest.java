package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.ClassSubjectAssignment;
import com.tttn.webthitracnghiem.model.Role;
import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.model.SharedDocument;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocumentSharingPolicyTest {
    private static final String YEAR = "2026-2027";
    private final ClassSubjectAssignmentRepository assignments = mock(ClassSubjectAssignmentRepository.class);
    private final StudentTrackingClassRepository classes = mock(StudentTrackingClassRepository.class);
    private final DocumentSharingPolicy policy = new DocumentSharingPolicy(assignments, classes);
    private final School school = new School();
    private final User teacher = new User();
    private final Subject math = new Subject();
    private StudentTrackingClass classA;
    private StudentTrackingClass classB;

    @BeforeEach
    void setUp() {
        school.setId(10);
        teacher.setId("teacher");
        teacher.setSchool(school);
        teacher.setRoles(Set.of(new Role("ROLE_TEACHER")));
        math.setId(100);
        classA = schoolClass(1, YEAR);
        classB = schoolClass(2, YEAR);
        when(classes.findBySchoolId(10)).thenReturn(List.of(classA, classB, schoolClass(3, "2025-2026")));
        when(assignments.findByTeacherId("teacher")).thenReturn(List.of(new ClassSubjectAssignment(classA, math, teacher)));
    }

    @Test
    void refusesFullGradeWhenAnotherClassLacksTheTeachersSubjectAssignment() {
        assertThrows(AccessDeniedException.class,
                () -> policy.authorize(teacher, 100, SharedDocument.Audience.GRADE, YEAR, 8, Set.of()));
    }

    @Test
    void grantsFullGradeWhenEveryActiveClassInThatYearIsAssigned() {
        when(assignments.findByTeacherId("teacher")).thenReturn(List.of(
                new ClassSubjectAssignment(classA, math, teacher), new ClassSubjectAssignment(classB, math, teacher)));
        assertEquals(math, policy.authorize(teacher, 100, SharedDocument.Audience.GRADE, YEAR, 8, Set.of()).subject());
    }

    @Test
    void acceptsAssignedClassesOnlyAndDeniesAnUnassignedSubject() {
        assertEquals(Set.of(1), policy.authorize(teacher, 100, SharedDocument.Audience.CLASSES, YEAR, null, Set.of(1)).classIds());
        assertThrows(AccessDeniedException.class,
                () -> policy.authorize(teacher, 100, SharedDocument.Audience.CLASSES, YEAR, null, Set.of(1, 2)));
        assertThrows(AccessDeniedException.class,
                () -> policy.authorize(teacher, 101, SharedDocument.Audience.SCHOOL, null, null, Set.of()));
    }

    private StudentTrackingClass schoolClass(int id, String year) {
        StudentTrackingClass result = new StudentTrackingClass("8-" + id, year);
        result.setId(id);
        result.setSchool(school);
        result.setGrade(8);
        return result;
    }
}
