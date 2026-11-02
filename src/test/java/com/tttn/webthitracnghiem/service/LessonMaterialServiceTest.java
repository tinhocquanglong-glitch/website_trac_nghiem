package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.*;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.LessonMaterialRepository;
import com.tttn.webthitracnghiem.repository.LessonRepository;
import com.tttn.webthitracnghiem.service.impl.LessonMaterialServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LessonMaterialServiceTest {

    private LessonMaterialRepository lessonMaterialRepository;
    private LessonRepository lessonRepository;
    private ClassSubjectAssignmentRepository classSubjectAssignmentRepository;
    private LessonMaterialServiceImpl service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        lessonMaterialRepository = mock(LessonMaterialRepository.class);
        lessonRepository = mock(LessonRepository.class);
        classSubjectAssignmentRepository = mock(ClassSubjectAssignmentRepository.class);

        service = new LessonMaterialServiceImpl(
                lessonMaterialRepository,
                lessonRepository,
                classSubjectAssignmentRepository
        );
        ReflectionTestUtils.setField(service, "uploadDir", tempDir.toString());
    }

    @Test
    void uploadMaterial_validPptx_success() {
        Lesson lesson = new Lesson();
        lesson.setId(101);
        when(lessonRepository.findById(101)).thenReturn(Optional.of(lesson));

        when(lessonMaterialRepository.save(any(LessonMaterial.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        User teacher = new User();
        teacher.setId("teacher1");
        teacher.setFullName("Nguyen Van A");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "lecture1.pptx",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "test pptx content".getBytes()
        );

        LessonMaterial result = service.uploadMaterial(101, teacher, file, "Bài 1: Khái niệm", "SLIDE");

        assertNotNull(result);
        assertEquals("Bài 1: Khái niệm", result.getTitle());
        assertEquals("lecture1.pptx", result.getOriginalFileName());
        assertEquals("pptx", result.getFileType());
        assertEquals("SLIDE", result.getMaterialType());
        assertTrue(result.getStoredFileName().endsWith(".pptx"));
        assertEquals(teacher, result.getTeacher());
        verify(lessonMaterialRepository).save(any(LessonMaterial.class));
    }

    @Test
    void uploadMaterial_unsupportedFormat_throwsException() {
        Lesson lesson = new Lesson();
        lesson.setId(101);

        User teacher = new User();
        teacher.setId("teacher1");

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "virus.exe",
                "application/octet-stream",
                "bad content".getBytes()
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                service.uploadMaterial(101, teacher, file, "Test", "SLIDE")
        );
        assertTrue(ex.getMessage().contains("không được hỗ trợ"));
    }

    @Test
    void getMaterialsForStudent_withAssignedTeacher_returnsTeacherMaterials() {
        User teacher = new User();
        teacher.setId("teacher_math");

        StudentTrackingClass trackingClass = new StudentTrackingClass();
        trackingClass.setId(1);
        trackingClass.setClassName("10A1");

        User student = new User();
        student.setId("student1");
        student.setTrackingClass(trackingClass);

        Subject subject = new Subject();
        subject.setId(10);
        subject.setName("Toán");

        SubjectClasses sc = new SubjectClasses();
        sc.setSubject(subject);

        Chapter chapter = new Chapter();
        chapter.setSubjectClasses(sc);

        Lesson lesson = new Lesson();
        lesson.setId(5);
        lesson.setChapter(chapter);

        when(lessonRepository.findById(5)).thenReturn(Optional.of(lesson));

        ClassSubjectAssignment assignment = new ClassSubjectAssignment();
        assignment.setTeacher(teacher);
        assignment.setSubject(subject);
        assignment.setTrackingClass(trackingClass);

        when(classSubjectAssignmentRepository.findByTrackingClassIdAndSubjectId(1, 10))
                .thenReturn(Optional.of(assignment));

        LessonMaterial material = new LessonMaterial();
        material.setId(1);
        material.setTitle("Slide Toán lớp 10");
        material.setTeacher(teacher);

        when(lessonMaterialRepository.findByLessonIdAndTeacherIdActive(5, "teacher_math"))
                .thenReturn(List.of(material));

        List<LessonMaterial> result = service.getMaterialsForStudent(5, student);

        assertEquals(1, result.size());
        assertEquals("Slide Toán lớp 10", result.get(0).getTitle());
    }

    @Test
    void getMaterialsForStudent_whenAssignedTeacherHasNoMaterials_returnsEmptyList_neverFallsBackToOtherTeacher() {
        User assignedTeacher = new User();
        assignedTeacher.setId("teacher_math_assigned");

        StudentTrackingClass trackingClass = new StudentTrackingClass();
        trackingClass.setId(1);
        trackingClass.setClassName("10A1");

        User student = new User();
        student.setId("student1");
        student.setTrackingClass(trackingClass);

        Subject subject = new Subject();
        subject.setId(10);
        subject.setName("Toán");

        SubjectClasses sc = new SubjectClasses();
        sc.setSubject(subject);

        Chapter chapter = new Chapter();
        chapter.setSubjectClasses(sc);

        Lesson lesson = new Lesson();
        lesson.setId(5);
        lesson.setChapter(chapter);

        when(lessonRepository.findById(5)).thenReturn(Optional.of(lesson));

        ClassSubjectAssignment assignment = new ClassSubjectAssignment();
        assignment.setTeacher(assignedTeacher);
        assignment.setSubject(subject);
        assignment.setTrackingClass(trackingClass);

        when(classSubjectAssignmentRepository.findByTrackingClassIdAndSubjectId(1, 10))
                .thenReturn(Optional.of(assignment));

        // GV của lớp chưa up tài liệu nào
        when(lessonMaterialRepository.findByLessonIdAndTeacherIdActive(5, "teacher_math_assigned"))
                .thenReturn(Collections.emptyList());

        List<LessonMaterial> result = service.getMaterialsForStudent(5, student);

        assertTrue(result.isEmpty(), "Khi GV bộ môn chưa tải bài giảng, học sinh phải nhận danh sách rỗng, không được lấy tài liệu GV khác");
        verify(lessonMaterialRepository, never()).findByLessonIdActive(anyInt());
    }

    @Test
    void getSharedMaterialsForTeacher_returnsColleagueMaterials() {
        LessonMaterial matOfTeacherB = new LessonMaterial();
        matOfTeacherB.setId(2);
        matOfTeacherB.setTitle("Slide bài giảng của Thầy B");

        when(lessonMaterialRepository.findByLessonIdAndTeacherIdNotActive(5, "teacher_A"))
                .thenReturn(List.of(matOfTeacherB));

        List<LessonMaterial> shared = service.getSharedMaterialsForTeacher(5, "teacher_A");

        assertEquals(1, shared.size());
        assertEquals("Slide bài giảng của Thầy B", shared.get(0).getTitle());
        verify(lessonMaterialRepository).findByLessonIdAndTeacherIdNotActive(5, "teacher_A");
    }

    @Test
    void getAssignedClassNamesForTeacher_returnsClassList() {
        Subject subject = new Subject();
        subject.setId(10);

        SubjectClasses sc = new SubjectClasses();
        sc.setSubject(subject);

        Chapter chapter = new Chapter();
        chapter.setSubjectClasses(sc);

        Lesson lesson = new Lesson();
        lesson.setId(5);
        lesson.setChapter(chapter);

        when(lessonRepository.findById(5)).thenReturn(Optional.of(lesson));

        StudentTrackingClass class1 = new StudentTrackingClass();
        class1.setClassName("10A1");

        StudentTrackingClass class2 = new StudentTrackingClass();
        class2.setClassName("10A2");

        ClassSubjectAssignment a1 = new ClassSubjectAssignment();
        a1.setTrackingClass(class1);

        ClassSubjectAssignment a2 = new ClassSubjectAssignment();
        a2.setTrackingClass(class2);

        when(classSubjectAssignmentRepository.findByTeacherIdAndSubjectId("teacher_1", 10))
                .thenReturn(List.of(a1, a2));

        List<String> classes = service.getAssignedClassNamesForTeacher(5, "teacher_1");

        assertEquals(List.of("10A1", "10A2"), classes);
    }

    @Test
    void deleteMaterial_softDeletes() {
        User teacher = new User();
        teacher.setId("teacher_1");

        LessonMaterial material = new LessonMaterial();
        material.setId(20);
        material.setStatus(1);
        material.setTeacher(teacher);

        when(lessonMaterialRepository.findById(20)).thenReturn(Optional.of(material));

        service.deleteMaterial(20, teacher, false);

        assertEquals(0, material.getStatus());
        verify(lessonMaterialRepository).save(material);
    }
}
