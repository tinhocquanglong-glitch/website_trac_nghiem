package com.tttn.webthitracnghiem.api;

import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.service.IExamService;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.web.bind.WebDataBinder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.List;
import java.sql.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

class ExamApiControllerTest {

    @AfterEach
    void clearSecurityContext() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void multipartCreateReturnsSmallResponseInsteadOfSerializingJpaGraph() {
        ExamApiController controller = new ExamApiController();
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "examService", mock(IExamService.class));

        Exam exam = new Exam();
        exam.setId(42);

        ResponseEntity<?> response = controller.save(
                exam, null, null, null, null, null,
                null, null, null, null, false);

        assertThat(response.getBody()).isInstanceOf(Map.class);
        assertThat(response.getBody()).isEqualTo(Map.of("id", 42));
        assertThat(response.getBody()).isNotInstanceOf(Exam.class);
    }

    @Test
    void getReturnsSummariesInsteadOfJpaEntities() {
        ExamApiController controller = new ExamApiController();
        IExamService service = mock(IExamService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "examService", service);

        Exam exam = new Exam();
        exam.setId(7);
        exam.setIdName("MD-0007");
        when(service.getAll()).thenReturn(List.of(exam));

        ResponseEntity<?> response = controller.get();

        assertThat(response.getBody()).isInstanceOf(List.class);
        List<?> summaries = (List<?>) response.getBody();
        assertThat(summaries).hasSize(1);
        assertThat(summaries.get(0)).isInstanceOf(ExamApiController.ExamSummary.class);
        ExamApiController.ExamSummary summary = (ExamApiController.ExamSummary) summaries.get(0);
        assertThat(summary.getId()).isEqualTo(7);
        assertThat(summary.getIdName()).isEqualTo("MD-0007");
    }

    @Test
    void updatePreservesExistingExamDatesWhenEditFormOmitsThem() {
        ExamApiController controller = new ExamApiController();
        IExamService service = mock(IExamService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "examService", service);

        Exam existing = new Exam();
        existing.setId(12);
        existing.setCreateDate(Date.valueOf("2026-10-01"));
        existing.setLastModify(Date.valueOf("2026-10-10"));
        when(service.findById(12)).thenReturn(existing);

        Exam edit = new Exam();
        edit.setId(12);
        edit.setIdName("MD-0012");
        edit.setNameExam("De thi da chinh sua");
        controller.save(edit, null, null, null, null, null,
                null, null, null, null, false);

        assertThat(edit.getCreateDate()).isEqualTo(existing.getCreateDate());
        assertThat(edit.getLastModify()).isEqualTo(existing.getLastModify());
        verify(service).save(edit);
    }

    @Test
    void emptyDateFieldsAreConvertedToNullBeforeExamBinding() {
        ExamApiController controller = new ExamApiController();
        Exam target = new Exam();
        WebDataBinder binder = new WebDataBinder(target, "exam");

        controller.trimEmptyExamFields(binder);
        binder.bind(new MutablePropertyValues(Map.of(
                "createDate", "",
                "lastModify", ""
        )));

        assertThat(binder.getBindingResult().hasErrors()).isFalse();
        assertThat(target.getCreateDate()).isNull();
        assertThat(target.getLastModify()).isNull();
    }

    @Test
    void teacherCannotEditExamCreatedByAnotherTeacher() {
        ExamApiController controller = new ExamApiController();
        IExamService service = mock(IExamService.class);
        com.tttn.webthitracnghiem.service.IUserService userService = mock(com.tttn.webthitracnghiem.service.IUserService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "examService", service);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "userService", userService);

        // Current user is teacher A
        com.tttn.webthitracnghiem.model.User teacherA = new com.tttn.webthitracnghiem.model.User();
        teacherA.setId("gv_toan_a");
        when(userService.findById("gv_toan_a")).thenReturn(teacherA);

        org.springframework.security.core.Authentication auth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "gv_toan_a", "pw", List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_TEACHER")));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);

        // Existing exam created by teacher B
        Exam existing = new Exam();
        existing.setId(99);
        com.tttn.webthitracnghiem.model.User teacherB = new com.tttn.webthitracnghiem.model.User();
        teacherB.setId("gv_van_b");
        existing.setUsers(teacherB);
        when(service.findById(99)).thenReturn(existing);

        Exam edit = new Exam();
        edit.setId(99);
        edit.setNameExam("De thi sua");

        ResponseEntity<?> response = controller.save(edit, null, null, null, null, null,
                null, null, null, null, false);

        assertThat(response.getStatusCodeValue()).isEqualTo(403);
        assertThat(response.getBody().toString()).contains("Bạn không có quyền chỉnh sửa bài thi của giáo viên khác");
    }

    @Test
    void cannotChangeTargetClassWhenExamHasTurns() {
        ExamApiController controller = new ExamApiController();
        IExamService service = mock(IExamService.class);
        com.tttn.webthitracnghiem.service.IUserService userService = mock(com.tttn.webthitracnghiem.service.IUserService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "examService", service);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "userService", userService);

        com.tttn.webthitracnghiem.model.User admin = new com.tttn.webthitracnghiem.model.User();
        admin.setId("admin");
        when(userService.findById("admin")).thenReturn(admin);
        org.springframework.security.core.Authentication auth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "admin", "pw", List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN")));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);

        Exam existing = new Exam();
        existing.setId(88);
        existing.setTurn(3); // Has 3 submissions
        existing.setTargetType("CLASS");
        com.tttn.webthitracnghiem.model.StudentTrackingClass cls1 = new com.tttn.webthitracnghiem.model.StudentTrackingClass();
        cls1.setId(101);
        existing.setTargetClass(cls1);
        when(service.findById(88)).thenReturn(existing);

        Exam edit = new Exam();
        edit.setId(88);
        edit.setNameExam("Sua lop giao de");

        // Try changing targetClassId to 102
        ResponseEntity<?> response = controller.save(edit, null, null, "CLASS", 10, 102,
                null, null, null, null, false);

        assertThat(response.getStatusCodeValue()).isEqualTo(400);
        assertThat(response.getBody().toString()).contains("Bài thi đã có học sinh nộp bài, không thể thay đổi lớp giao bài");
    }

    @Test
    void syncExamScoresIsTriggeredWhenScoreTypeChanges() {
        ExamApiController controller = new ExamApiController();
        IExamService service = mock(IExamService.class);
        com.tttn.webthitracnghiem.service.IUserService userService = mock(com.tttn.webthitracnghiem.service.IUserService.class);
        com.tttn.webthitracnghiem.service.StudentTrackingService trackingService = mock(com.tttn.webthitracnghiem.service.StudentTrackingService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "examService", service);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "userService", userService);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "studentTrackingService", trackingService);

        com.tttn.webthitracnghiem.model.User admin = new com.tttn.webthitracnghiem.model.User();
        admin.setId("admin");
        when(userService.findById("admin")).thenReturn(admin);
        org.springframework.security.core.Authentication auth =
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        "admin", "pw", List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN")));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);

        Exam existing = new Exam();
        existing.setId(77);
        existing.setTurn(5); // Has 5 submissions
        existing.setScoreType("REGULAR_1");
        existing.setGradeMonth(10);
        when(service.findById(77)).thenReturn(existing);

        Exam edit = new Exam();
        edit.setId(77);
        edit.setNameExam("Doi sang diem giua ky");
        edit.setTurn(5);

        // Edit scoreType to MIDTERM, month to 11
        ResponseEntity<?> response = controller.save(edit, null, null, null, null, null,
                null, null, "MIDTERM", 11, null, false, null);

        assertThat(response.getStatusCodeValue()).isEqualTo(200);
        verify(trackingService).syncExamScoresAfterEdit(edit, "REGULAR_1", 10, "MIDTERM", 11);
    }
}
