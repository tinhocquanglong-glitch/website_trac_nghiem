package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.Classes;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.repository.ClassesRepository;
import com.tttn.webthitracnghiem.repository.ExamRepository;
import com.tttn.webthitracnghiem.repository.SubjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExamCodeGeneratorServiceTest {

    @Mock
    private ExamRepository examRepository;

    @Mock
    private SubjectRepository subjectRepository;

    @Mock
    private ClassesRepository classesRepository;

    private ExamCodeGeneratorService service;

    @BeforeEach
    void setUp() {
        service = new ExamCodeGeneratorService(examRepository, subjectRepository, classesRepository);
    }

    @Test
    void testGenerateCodeWithSubjectAndGrade() {
        Subject toan = new Subject();
        toan.setId(1);
        toan.setName("Toán học");
        when(subjectRepository.findById(1)).thenReturn(Optional.of(toan));

        Classes lop9A = new Classes();
        lop9A.setId(9);
        lop9A.setGrade(9);
        lop9A.setNameClass("9A1");
        when(classesRepository.findById(9)).thenReturn(Optional.of(lop9A));

        when(examRepository.existsByIdName(anyString())).thenReturn(false);

        String code = service.generateUniqueExamCode(1, 9, "teacher1");

        assertNotNull(code);
        assertTrue(code.startsWith("TOAN9_"), "Mã đề môn Toán lớp 9 phải bắt đầu bằng TOAN9_, thực tế: " + code);
        assertTrue(service.isCodeAvailable(code) == false, "Mã vừa sinh phải nằm trong cache giữ chỗ!");

        service.releaseReservation(code);
        assertTrue(service.isCodeAvailable(code) == true, "Sau khi giải phóng, mã phải khả dụng trở lại!");
    }

    @Test
    void testGenerateCodeFallbackWhenNoSubjectOrGrade() {
        when(examRepository.existsByIdName(anyString())).thenReturn(false);

        String code = service.generateUniqueExamCode(null, null, "teacher2");

        assertNotNull(code);
        assertTrue(code.startsWith("DE_"), "Mã đề mặc định khi chưa chọn môn phải bắt đầu bằng DE_, thực tế: " + code);
    }

    @Test
    void testRetryWhenCandidateExistsInDatabase() {
        Subject hoa = new Subject();
        hoa.setId(3);
        hoa.setName("Hóa học");
        when(subjectRepository.findById(3)).thenReturn(Optional.of(hoa));

        // Lần đầu giả lập bị trùng trong DB, lần sau không trùng
        when(examRepository.existsByIdName(anyString()))
                .thenReturn(true)
                .thenReturn(false);

        String code = service.generateUniqueExamCode(3, null, "teacher3");

        assertNotNull(code);
        assertTrue(code.startsWith("HOA_"));
        verify(examRepository, atLeast(2)).existsByIdName(anyString());
    }

    @Test
    void testReservationPreventsRaceCondition() {
        when(examRepository.existsByIdName(anyString())).thenReturn(false);

        String code1 = service.generateUniqueExamCode(null, null, "userA");
        String code2 = service.generateUniqueExamCode(null, null, "userB");

        assertNotEquals(code1, code2, "Hai lần sinh liên tiếp không được phép sinh trùng mã nhau!");
    }
}
