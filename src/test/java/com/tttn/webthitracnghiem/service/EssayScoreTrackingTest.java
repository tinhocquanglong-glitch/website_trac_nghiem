package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.ClassSubjectAssignment;
import com.tttn.webthitracnghiem.model.Exam;
import com.tttn.webthitracnghiem.model.Result;
import com.tttn.webthitracnghiem.model.StudentMonthlyRecord;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.TrackedStudent;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository;
import com.tttn.webthitracnghiem.repository.StudentMonthlyRecordRepository;
import com.tttn.webthitracnghiem.repository.StudentSemesterRecordRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.repository.TrackedStudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EssayScoreTrackingTest {
    private final TrackedStudentRepository roster = mock(TrackedStudentRepository.class);
    private final StudentMonthlyRecordRepository monthly = mock(StudentMonthlyRecordRepository.class);
    private final ClassSubjectAssignmentRepository assignments = mock(ClassSubjectAssignmentRepository.class);
    private final StudentTrackingService service = new StudentTrackingService(mock(StudentTrackingClassRepository.class),
            roster, mock(StudentSemesterRecordRepository.class), monthly, mock(StudentTrackingExcelParser.class));
    private final TrackedStudent student = new TrackedStudent();
    private final Exam exam = new Exam();
    private final Result result = new Result();

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "assignmentRepository", assignments);
        var group = new StudentTrackingClass();
        group.setId(10);
        var teacher = new User();
        teacher.setId("teacher");
        var pupil = new User();
        pupil.setFullName("Học sinh");
        pupil.setTrackingClass(group);
        var subject = new Subject();
        subject.setId(20);
        student.setId(30);
        student.setTrackingClass(group);
        exam.setId(40);
        exam.setSubject(subject);
        exam.setScoreType(" MID_TERM_1 ");
        result.setExam(exam);
        result.setUsers(pupil);
        result.setMark(6.5);
        result.setEndTime(Timestamp.valueOf("2025-10-10 10:00:00"));
        when(assignments.findByTrackingClassIdAndSubjectId(10, 20))
                .thenReturn(Optional.of(new ClassSubjectAssignment(group, subject, teacher)));
        when(roster.findForExamScore(10, "Học sinh")).thenReturn(Optional.of(student));
    }

    @Test
    void replacesTheScoreInTheOriginalBookEvenWhenTheRegradeIsLower() {
        var original = new StudentMonthlyRecord();
        original.setStudent(student);
        original.setMonth(9);
        original.setRegularScore1(new BigDecimal("8"));
        original.setMidtermScore(new BigDecimal("9"));
        when(monthly.findFirstByExamIdAndStudentIdAndTeacherIdAndSubjectIdOrderByIdDesc(40, 30, "teacher", 20))
                .thenReturn(Optional.of(original));
        when(monthly.findByStudentIdInAndSemesterAndMonthAndTeacherIdAndSubjectId(List.of(30), 1, 9, "teacher", 20))
                .thenReturn(List.of(original));

        var sync = service.recordEssayScore(result);

        assertThat(sync.month()).isEqualTo(9);
        assertThat(result.getScoreMonth()).isEqualTo(9);
        assertThat(original.getMidtermScore()).isEqualByComparingTo("6.5");
        assertThat(original.getRegularScore1()).isEqualByComparingTo("8");
        assertThat(original.getAverageScore()).isEqualByComparingTo("7");
        verify(monthly).save(original);
    }

    @Test
    void usesTheSubmissionMonthWhenTheOldExamAndResultHaveNoMonth() {
        var sync = service.recordEssayScore(result);

        assertThat(sync.month()).isEqualTo(10);
        assertThat(sync.semester()).isEqualTo(1);
        assertThat(result.getScoreMonth()).isEqualTo(10);
        verify(monthly).save(argThat(record -> record.getMonth() == 10 && record.getExamId() == 40
                && record.getMidtermScore().compareTo(new BigDecimal("6.5")) == 0));
    }

    @Test
    void honorsTheConfiguredMonthAfterTheExamMonthWasEdited() {
        exam.setGradeMonth(11);
        result.setScoreMonth(10);

        var sync = service.recordEssayScore(result);

        assertThat(sync.month()).isEqualTo(11);
        assertThat(result.getScoreMonth()).isEqualTo(11);
        verify(monthly).save(argThat(record -> record.getMonth() == 11));
    }

    @Test
    void explainsAMissingRosterInsteadOfReportingTheScoreWasSynced() {
        exam.setGradeMonth(11);
        when(roster.findForExamScore(10, "Học sinh")).thenReturn(Optional.empty());

        var sync = service.recordEssayScore(result);

        assertThat(sync.warning()).contains("chưa có tên trong sổ");
        verify(monthly, never()).save(any());
    }
}
