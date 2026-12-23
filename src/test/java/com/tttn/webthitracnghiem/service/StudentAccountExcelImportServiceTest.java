package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.*;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.repository.UserRepository;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentAccountExcelImportServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private IUserService userService;

    @Mock
    private StudentTrackingClassRepository trackingClassRepository;

    @Mock
    private StudentTrackingService trackingService;

    @Mock
    private IRoleService roleService;

    private StudentAccountExcelImportService service;
    private StudentTrackingClass sampleClass;

    @BeforeEach
    void setUp() {
        service = new StudentAccountExcelImportService(
                userRepository, userService, trackingClassRepository, trackingService, roleService);

        sampleClass = new StudentTrackingClass("9A1", "2024-2025");
        sampleClass.setId(101);
        sampleClass.setGrade(9);

        School school = new School();
        school.setId(1);
        school.setName("THCS Test School");
        sampleClass.setSchool(school);
    }

    @Test
    void testGenerateTemplate() throws IOException {
        when(trackingClassRepository.findById(101)).thenReturn(Optional.of(sampleClass));

        byte[] templateBytes = service.generateTemplate(101);
        assertNotNull(templateBytes);
        assertTrue(templateBytes.length > 0);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(templateBytes))) {
            assertEquals("Danh_sach_hoc_sinh", wb.getSheetAt(0).getSheetName());
            assertEquals(6, wb.getSheetAt(0).getLastRowNum()); // title + note + blank + header + 3 samples (indices 0..6)
        }
    }

    @Test
    void testPreviewImportWithGeneratedTemplate() throws IOException {
        when(trackingClassRepository.findById(101)).thenReturn(Optional.of(sampleClass));
        when(userRepository.findStudentsByClassId(101)).thenReturn(List.of());
        when(userRepository.existsById(anyString())).thenReturn(false);

        byte[] templateBytes = service.generateTemplate(101);
        MockMultipartFile file = new MockMultipartFile(
                "file", "template.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", templateBytes);

        StudentImportPreviewResponse preview = service.previewImport(file, 101, "CLASS_ORDER", "123456");

        assertTrue(preview.isSuccess());
        assertEquals("9A1", preview.getClassName());
        assertEquals(3, preview.getTotalRows());
        assertEquals(3, preview.getValidCount());
        assertEquals(0, preview.getExistingCount());

        StudentImportRow row1 = preview.getRows().get(0);
        assertEquals("Nguyễn Văn An", row1.getFullName());
        assertEquals("15/08/2010", row1.getDob());
        assertEquals("hs_9a1_01", row1.getGeneratedUsername());
        assertEquals("15082010", row1.getGeneratedPassword()); // pass from DOB
        assertEquals("READY", row1.getStatus());
    }

    @Test
    void testPreviewImportSkipsExistingStudents() throws IOException {
        when(trackingClassRepository.findById(101)).thenReturn(Optional.of(sampleClass));

        User existingStudent = new User();
        existingStudent.setId("hs_9a1_01");
        existingStudent.setFullName("Nguyễn Văn An");
        when(userRepository.findStudentsByClassId(101)).thenReturn(List.of(existingStudent));

        byte[] templateBytes = service.generateTemplate(101);
        MockMultipartFile file = new MockMultipartFile(
                "file", "template.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", templateBytes);

        StudentImportPreviewResponse preview = service.previewImport(file, 101, "CLASS_ORDER", "123456");

        assertTrue(preview.isSuccess());
        assertEquals(3, preview.getTotalRows());
        assertEquals(2, preview.getValidCount());
        assertEquals(1, preview.getExistingCount()); // Nguyễn Văn An skipped

        StudentImportRow row1 = preview.getRows().get(0);
        assertEquals("EXISTED", row1.getStatus());
    }

    @Test
    void testExecuteImportSuccess() throws IOException {
        when(trackingClassRepository.findById(101)).thenReturn(Optional.of(sampleClass));
        when(userRepository.findStudentsByClassId(101)).thenReturn(List.of());
        when(userRepository.existsById(anyString())).thenReturn(false);

        Role roleUser = new Role("ROLE_USER");
        when(roleService.findByName("ROLE_USER")).thenReturn(roleUser);

        byte[] templateBytes = service.generateTemplate(101);
        MockMultipartFile file = new MockMultipartFile(
                "file", "template.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", templateBytes);

        StudentImportExecutionResponse result = service.executeImport(file, 101, "CLASS_ORDER", "123456", "teacher1");

        assertTrue(result.isSuccess());
        assertEquals(3, result.getCreatedCount());
        assertEquals(0, result.getSkippedCount());
        assertEquals(0, result.getErrorCount());
        verify(userService, times(3)).save(any(User.class));
    }

    @Test
    void testGenerateCredentialReport() throws IOException {
        StudentImportRow r1 = new StudentImportRow();
        r1.setOrder(1);
        r1.setFullName("Nguyễn Văn An");
        r1.setGeneratedUsername("hs_9a1_01");
        r1.setGeneratedPassword("15082010");
        r1.setDob("15/08/2010");
        r1.setGender("Nam");
        r1.setPhoneNumber("0912345678");
        r1.setMessage("Đã tạo");

        byte[] reportBytes = service.generateCredentialReport("9A1", List.of(r1));
        assertNotNull(reportBytes);
        assertTrue(reportBytes.length > 0);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(reportBytes))) {
            assertEquals("Tai_khoan_hoc_sinh", wb.getSheetAt(0).getSheetName());
            assertEquals(4, wb.getSheetAt(0).getLastRowNum());
        }
    }

    @Test
    void testPreviewImportWithNameDobScheme() throws IOException {
        when(trackingClassRepository.findById(101)).thenReturn(Optional.of(sampleClass));
        when(userRepository.findStudentsByClassId(101)).thenReturn(List.of());
        when(userRepository.existsById(anyString())).thenReturn(false);

        byte[] templateBytes = service.generateTemplate(101);
        MockMultipartFile file = new MockMultipartFile(
                "file", "template.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", templateBytes);

        StudentImportPreviewResponse preview = service.previewImport(file, 101, "NAME_DOB", "123456");

        assertTrue(preview.isSuccess());
        assertEquals(3, preview.getValidCount());
        assertEquals("an.nv.150810", preview.getRows().get(0).getGeneratedUsername());
        assertEquals("binh.tt.201110", preview.getRows().get(1).getGeneratedUsername());
        assertEquals("cuong.lh.050310", preview.getRows().get(2).getGeneratedUsername());
    }
}
