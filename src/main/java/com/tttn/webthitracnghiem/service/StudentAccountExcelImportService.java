package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.*;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.repository.UserRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service nhập học sinh từ file Excel và tự động sinh tài khoản cho Giáo viên chủ nhiệm.
 * Cơ chế bảo vệ Zero-Collision: chống trùng lặp đa tầng, giữ chỗ Reservation Cache,
 * đối soát học sinh đã có trong lớp (Idempotency), sinh mật khẩu thông minh theo ngày sinh.
 */
@Service
public class StudentAccountExcelImportService {

    private static final Logger logger = LoggerFactory.getLogger(StudentAccountExcelImportService.class);
    private static final Pattern PHONE_PATTERN = Pattern.compile("^((\\(84\\)\\+)|(0))[1-9][\\d]{8}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.-]*@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$");
    private static final long RESERVATION_TTL_MS = 10 * 60 * 1000L; // 10 phút

    private final UserRepository userRepository;
    private final IUserService userService;
    private final StudentTrackingClassRepository trackingClassRepository;
    private final StudentTrackingService trackingService;
    private final IRoleService roleService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    // Bộ nhớ đệm giữ chỗ tạm thời cho các tài khoản đang trong quá trình sinh
    private final ConcurrentHashMap<String, Long> reservationCache = new ConcurrentHashMap<>();

    public StudentAccountExcelImportService(UserRepository userRepository,
                                           IUserService userService,
                                           StudentTrackingClassRepository trackingClassRepository,
                                           StudentTrackingService trackingService,
                                           IRoleService roleService) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.trackingClassRepository = trackingClassRepository;
        this.trackingService = trackingService;
        this.roleService = roleService;
    }

    /**
     * Tạo file Excel mẫu chuẩn (.xlsx) để giáo viên tải về điền danh sách học sinh.
     */
    public byte[] generateTemplate(Integer classId) throws IOException {
        String className = "Lớp";
        String schoolYear = "";
        String schoolName = "";
        if (classId != null) {
            Optional<StudentTrackingClass> opt = trackingClassRepository.findById(classId);
            if (opt.isPresent()) {
                StudentTrackingClass tc = opt.get();
                className = tc.getClassName();
                schoolYear = tc.getSchoolYear() != null ? tc.getSchoolYear() : "";
                if (tc.getSchool() != null && tc.getSchool().getName() != null) {
                    schoolName = tc.getSchool().getName();
                }
            }
        }

        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Danh_sach_hoc_sinh");
            sheet.setDisplayGridlines(true);

            // Styles
            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle noteStyle = workbook.createCellStyle();
            Font noteFont = workbook.createFont();
            noteFont.setItalic(true);
            noteFont.setFontHeightInPoints((short) 10);
            noteFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            noteStyle.setFont(noteFont);
            noteStyle.setWrapText(true);

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setBorder(headerStyle);

            CellStyle dataStyle = workbook.createCellStyle();
            setBorder(dataStyle);
            dataStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle centerStyle = workbook.createCellStyle();
            setBorder(centerStyle);
            centerStyle.setAlignment(HorizontalAlignment.CENTER);
            centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            // Dòng 1: Tiêu đề
            Row r0 = sheet.createRow(0);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("DANH SÁCH HỌC SINH - " + className.toUpperCase(Locale.ROOT)
                    + (!schoolYear.isEmpty() ? " (NĂM HỌC " + schoolYear + ")" : "")
                    + (!schoolName.isEmpty() ? " - " + schoolName : ""));
            c0.setCellStyle(titleStyle);
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 7));

            // Dòng 2: Hướng dẫn
            Row r1 = sheet.createRow(1);
            Cell c1 = r1.createCell(0);
            c1.setCellValue("HƯỚNG DẪN: Thầy cô điền danh sách học sinh vào bảng bên dưới. Cột [Họ và tên] là bắt buộc. "
                    + "Cột [Ngày sinh] khuyến khích điền để hệ thống tự động sinh Mật khẩu ban đầu (dd/MM/yyyy). Các cột khác có thể để trống nếu chưa có.");
            c1.setCellStyle(noteStyle);
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(1, 1, 0, 7));
            r1.setHeightInPoints(28);

            // Dòng 3: Tiêu đề cột (Headers)
            String[] headers = {
                    "STT", "Họ và tên (*)", "Ngày sinh (dd/MM/yyyy)", "Giới tính (Nam/Nữ)",
                    "Mã học sinh / Định danh", "SĐT phụ huynh", "Email", "Ghi chú"
            };
            Row r3 = sheet.createRow(3);
            r3.setHeightInPoints(26);
            for (int i = 0; i < headers.length; i++) {
                Cell ch = r3.createCell(i);
                ch.setCellValue(headers[i]);
                ch.setCellStyle(headerStyle);
            }

            // Dữ liệu mẫu (3 học sinh mẫu)
            String[][] sampleData = {
                    {"1", "Nguyễn Văn An", "15/08/2010", "Nam", "HS2024001", "0912345678", "an.nv@gmail.com", "Mẫu"},
                    {"2", "Trần Thị Bình", "20/11/2010", "Nữ", "HS2024002", "0987654321", "", "Mẫu"},
                    {"3", "Lê Hoàng Cường", "05/03/2010", "Nam", "HS2024003", "", "", "Mẫu"}
            };

            for (int rowIdx = 0; rowIdx < sampleData.length; rowIdx++) {
                Row row = sheet.createRow(4 + rowIdx);
                row.setHeightInPoints(20);
                for (int colIdx = 0; colIdx < sampleData[rowIdx].length; colIdx++) {
                    Cell cell = row.createCell(colIdx);
                    cell.setCellValue(sampleData[rowIdx][colIdx]);
                    if (colIdx == 0 || colIdx == 2 || colIdx == 3 || colIdx == 4) {
                        cell.setCellStyle(centerStyle);
                    } else {
                        cell.setCellStyle(dataStyle);
                    }
                }
            }

            // Auto-size columns
            int[] colWidths = {2200, 7000, 5600, 4200, 5200, 4600, 6000, 4200};
            for (int i = 0; i < colWidths.length; i++) {
                sheet.setColumnWidth(i, colWidths[i]);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    /**
     * Đọc và phân tích file Excel để xem trước (Preview) danh sách học sinh cùng tài khoản/mật khẩu dự kiến.
     */
    public StudentImportPreviewResponse previewImport(MultipartFile file, Integer classId,
                                                      String usernameScheme, String defaultPassword) throws IOException {
        cleanExpiredReservations();

        StudentTrackingClass trackingClass = trackingClassRepository.findById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lớp học có mã ID: " + classId));

        StudentImportPreviewResponse response = new StudentImportPreviewResponse();
        response.setClassName(trackingClass.getClassName());

        // Lấy danh sách học sinh hiện tại của lớp để đối soát chống trùng
        List<User> existingUsersInClass = userRepository.findStudentsByClassId(classId);
        Set<String> existingNames = new HashSet<>();
        for (User u : existingUsersInClass) {
            if (u.getFullName() != null) {
                existingNames.add(normalizeForComparison(u.getFullName()));
            }
        }

        List<StudentImportRow> rows = new ArrayList<>();
        Set<String> reservedInCurrentBatch = new HashSet<>();

        String classSlug = toSlug(trackingClass.getClassName());
        if (classSlug.isEmpty()) {
            classSlug = "lop" + trackingClass.getId();
        }

        try (InputStream is = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(is)) {

            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);

            // Tìm dòng tiêu đề cột
            HeaderMapping mapping = findHeaderMapping(sheet, formatter);
            if (mapping == null) {
                response.setSuccess(false);
                response.setMessage("Không tìm thấy cột [Họ và tên] trong file Excel. Vui lòng kiểm tra lại định dạng file!");
                return response;
            }

            int validCount = 0;
            int existingCount = 0;
            int invalidCount = 0;
            int orderSeq = 1;

            int lastRow = sheet.getLastRowNum();
            for (int r = mapping.headerRowIndex + 1; r <= lastRow; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String fullName = extractFullName(row, mapping, formatter);
                if (fullName == null || fullName.trim().isEmpty()) {
                    continue; // Dòng trống
                }

                String cleanName = cleanAndCapitalizeFullName(fullName);
                if (isFooterOrIgnoredRow(cleanName)) {
                    break; // Gặp dòng tổng kết hoặc chữ ký GVCN
                }

                StudentImportRow item = new StudentImportRow();
                item.setRowIndex(r + 1);
                item.setOrder(orderSeq++);
                item.setFullName(cleanName);

                // Ngày sinh
                String dobStr = extractDob(row, mapping.colDob, formatter);
                item.setDob(dobStr);

                // Giới tính
                String gender = mapping.colGender >= 0 ? cellValue(row.getCell(mapping.colGender), formatter).trim() : "";
                item.setGender(gender);

                // Mã học sinh
                String code = mapping.colCode >= 0 ? cellValue(row.getCell(mapping.colCode), formatter).trim() : "";
                item.setStudentCode(code);

                // SĐT phụ huynh
                String phone = mapping.colPhone >= 0 ? cellValue(row.getCell(mapping.colPhone), formatter).trim() : "";
                item.setPhoneNumber(phone);

                // Email
                String email = mapping.colEmail >= 0 ? cellValue(row.getCell(mapping.colEmail), formatter).trim() : "";
                item.setEmail(email);

                // Kiểm tra xem học sinh đã có trong lớp chưa (Idempotency)
                String normalizedName = normalizeForComparison(cleanName);
                if (existingNames.contains(normalizedName)) {
                    item.setStatus("EXISTED");
                    item.setMessage("Học sinh đã có trong lớp (sẽ tự động bỏ qua)");
                    existingCount++;
                } else if (cleanName.length() < 2 || cleanName.length() > 150) {
                    item.setStatus("INVALID");
                    item.setMessage("Họ tên không hợp lệ (độ dài 2 - 150 ký tự)");
                    invalidCount++;
                } else {
                    // Sinh tên đăng nhập duy nhất
                    String username = generateUniqueUsername(cleanName, classSlug, item.getOrder(), code, dobStr, usernameScheme, reservedInCurrentBatch);
                    reservedInCurrentBatch.add(username.toLowerCase(Locale.ROOT));
                    item.setGeneratedUsername(username);

                    // Sinh mật khẩu
                    String password = generatePassword(dobStr, defaultPassword);
                    item.setGeneratedPassword(password);

                    item.setStatus("READY");
                    item.setMessage("Hợp lệ - Sẵn sàng tạo tài khoản");
                    validCount++;
                }

                rows.add(item);
            }

            response.setSuccess(true);
            response.setRows(rows);
            response.setTotalRows(rows.size());
            response.setValidCount(validCount);
            response.setExistingCount(existingCount);
            response.setInvalidCount(invalidCount);
            response.setMessage("Đã phân tích thành công " + rows.size() + " dòng từ file Excel.");
            return response;

        } catch (Exception ex) {
            logger.error("Lỗi khi đọc file Excel học sinh: {}", ex.getMessage(), ex);
            response.setSuccess(false);
            response.setMessage("Không thể đọc file Excel: " + ex.getMessage());
            return response;
        }
    }

    /**
     * Thực thi tạo tài khoản học sinh hàng loạt và đồng bộ vào Lớp & Sổ theo dõi.
     */
    public StudentImportExecutionResponse executeImport(MultipartFile file, Integer classId,
                                                        String usernameScheme, String defaultPassword,
                                                        String operatorUsername) throws IOException {
        cleanExpiredReservations();

        StudentTrackingClass trackingClass = trackingClassRepository.findById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lớp học có mã ID: " + classId));

        Role roleStudent = roleService.findByName("ROLE_USER");
        if (roleStudent == null) {
            throw new IllegalStateException("Hệ thống chưa có quyền ROLE_USER cho học sinh.");
        }

        // Chạy lại preview để đảm bảo dữ liệu chuẩn xác
        StudentImportPreviewResponse preview = previewImport(file, classId, usernameScheme, defaultPassword);
        if (!preview.isSuccess()) {
            StudentImportExecutionResponse errResp = new StudentImportExecutionResponse();
            errResp.setSuccess(false);
            errResp.setMessage(preview.getMessage());
            return errResp;
        }

        StudentImportExecutionResponse response = new StudentImportExecutionResponse();
        response.setClassName(trackingClass.getClassName());
        response.setTotalProcessed(preview.getRows().size());

        List<StudentImportRow> createdList = new ArrayList<>();
        int createdCount = 0;
        int skippedCount = 0;
        int errorCount = 0;

        for (StudentImportRow row : preview.getRows()) {
            if ("EXISTED".equals(row.getStatus())) {
                skippedCount++;
                continue;
            }
            if ("INVALID".equals(row.getStatus())) {
                errorCount++;
                continue;
            }

            try {
                String username = row.getGeneratedUsername();
                String plainPass = row.getGeneratedPassword();

                // Tạo User entity
                User student = new User();
                student.setId(username);
                student.setFullName(row.getFullName());
                student.setPassWord(passwordEncoder.encode(plainPass));
                student.setRePassWord(student.getPassWord());

                // Email
                String email = (row.getEmail() != null && EMAIL_PATTERN.matcher(row.getEmail()).matches())
                        ? row.getEmail().trim().toLowerCase(Locale.ROOT)
                        : (username.toLowerCase(Locale.ROOT) + "@student.school.vn");
                if (userService.isActiveEmail(email, username)) {
                    email = username.toLowerCase(Locale.ROOT) + "_" + System.currentTimeMillis() % 10000 + "@student.school.vn";
                }
                student.setEmail(email);

                // Phone
                String phone = (row.getPhoneNumber() != null && PHONE_PATTERN.matcher(row.getPhoneNumber()).matches())
                        ? row.getPhoneNumber().trim() : "0900000000";
                student.setPhoneNumber(phone);

                student.setAddress("Học sinh lớp " + trackingClass.getClassName());
                student.setImg("/img/avatar/default.jpg");
                student.setCreateDate(new java.sql.Date(System.currentTimeMillis()));
                student.setSchool(trackingClass.getSchool());
                student.setTrackingClass(trackingClass);

                // Cấp học
                if (trackingClass.getGrade() != null) {
                    int g = trackingClass.getGrade();
                    student.setSchoolLevel(g <= 5 ? 1 : (g <= 9 ? 2 : 3));
                }
                student.setStatus(1);
                student.setRoles(Set.of(roleStudent));

                // Lưu vào CSDL
                if (userService.userExists(username)) {
                    User existing = userService.findById(username);
                    userService.reactivateUser(existing, student, student.getPassWord(), student.getRoles());
                } else {
                    userService.save(student);
                }

                // Đồng bộ vào Sổ theo dõi nề nếp & học tập
                try {
                    trackingService.addStudentIfNotExists(classId, row.getFullName());
                } catch (Exception ex) {
                    logger.warn("Không thể đồng bộ vào sổ theo dõi cho học sinh [{}]: {}", row.getFullName(), ex.getMessage());
                }

                row.setStatus("CREATED");
                row.setMessage("Đã tạo tài khoản thành công");
                createdList.add(row);
                createdCount++;

                // Giải phóng giữ chỗ sau khi commit
                reservationCache.remove(username.toLowerCase(Locale.ROOT));

            } catch (Exception ex) {
                logger.error("Lỗi khi tạo tài khoản học sinh [{}]: {}", row.getFullName(), ex.getMessage(), ex);
                row.setStatus("ERROR");
                row.setMessage("Lỗi: " + ex.getMessage());
                errorCount++;
            }
        }

        response.setSuccess(true);
        response.setCreatedCount(createdCount);
        response.setSkippedCount(skippedCount);
        response.setErrorCount(errorCount);
        response.setCreatedStudents(createdList);
        response.setMessage(String.format("Hoàn tất: Đã cấp %d tài khoản mới, bỏ qua %d học sinh đã có, %d lỗi.",
                createdCount, skippedCount, errorCount));

        logger.info("Imported students for class '{}' by user '{}': created={}, skipped={}, error={}",
                trackingClass.getClassName(), operatorUsername, createdCount, skippedCount, errorCount);

        return response;
    }

    /**
     * Xuất file Excel danh sách tài khoản & mật khẩu vừa cấp để GVCN bàn giao cho học sinh/phụ huynh.
     */
    public byte[] generateCredentialReport(String className, List<StudentImportRow> students) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Tai_khoan_hoc_sinh");
            sheet.setDisplayGridlines(true);

            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 13);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle noteStyle = workbook.createCellStyle();
            Font noteFont = workbook.createFont();
            noteFont.setItalic(true);
            noteFont.setFontHeightInPoints((short) 9);
            noteFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            noteStyle.setFont(noteFont);
            noteStyle.setWrapText(true);

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setBorder(headerStyle);

            CellStyle dataStyle = workbook.createCellStyle();
            setBorder(dataStyle);
            dataStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle centerStyle = workbook.createCellStyle();
            setBorder(centerStyle);
            centerStyle.setAlignment(HorizontalAlignment.CENTER);
            centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle codeStyle = workbook.createCellStyle();
            setBorder(codeStyle);
            Font codeFont = workbook.createFont();
            codeFont.setBold(true);
            codeFont.setColor(IndexedColors.DARK_TEAL.getIndex());
            codeStyle.setFont(codeFont);
            codeStyle.setAlignment(HorizontalAlignment.CENTER);
            codeStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            // Dòng 0: Tiêu đề
            Row r0 = sheet.createRow(0);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("DANH SÁCH TÀI KHOẢN VÀ MẬT KHẨU HỌC SINH - LỚP " + (className != null ? className.toUpperCase(Locale.ROOT) : ""));
            c0.setCellStyle(titleStyle);
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 7));

            // Dòng 1: Ghi chú
            Row r1 = sheet.createRow(1);
            Cell c1 = r1.createCell(0);
            c1.setCellValue("LƯU Ý BẢO MẬT: Thầy cô bàn giao tài khoản và mật khẩu khởi tạo cho phụ huynh/học sinh. "
                    + "Khuyến khích học sinh đổi mật khẩu sau lần đăng nhập đầu tiên.");
            c1.setCellStyle(noteStyle);
            sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(1, 1, 0, 7));
            r1.setHeightInPoints(24);

            // Dòng 3: Headers
            String[] headers = {
                    "STT", "Họ và tên", "Tên đăng nhập (Username)", "Mật khẩu ban đầu",
                    "Ngày sinh", "Giới tính", "SĐT liên hệ", "Trạng thái"
            };
            Row r3 = sheet.createRow(3);
            r3.setHeightInPoints(25);
            for (int i = 0; i < headers.length; i++) {
                Cell ch = r3.createCell(i);
                ch.setCellValue(headers[i]);
                ch.setCellStyle(headerStyle);
            }

            // Dữ liệu
            int rowIdx = 4;
            int stt = 1;
            if (students != null) {
                for (StudentImportRow s : students) {
                    Row row = sheet.createRow(rowIdx++);
                    row.setHeightInPoints(20);

                    Cell cell0 = row.createCell(0);
                    cell0.setCellValue(stt++);
                    cell0.setCellStyle(centerStyle);

                    Cell cell1 = row.createCell(1);
                    cell1.setCellValue(s.getFullName() != null ? s.getFullName() : "");
                    cell1.setCellStyle(dataStyle);

                    Cell cell2 = row.createCell(2);
                    cell2.setCellValue(s.getGeneratedUsername() != null ? s.getGeneratedUsername() : "");
                    cell2.setCellStyle(codeStyle);

                    Cell cell3 = row.createCell(3);
                    cell3.setCellValue(s.getGeneratedPassword() != null ? s.getGeneratedPassword() : "");
                    cell3.setCellStyle(codeStyle);

                    Cell cell4 = row.createCell(4);
                    cell4.setCellValue(s.getDob() != null ? s.getDob() : "");
                    cell4.setCellStyle(centerStyle);

                    Cell cell5 = row.createCell(5);
                    cell5.setCellValue(s.getGender() != null ? s.getGender() : "");
                    cell5.setCellStyle(centerStyle);

                    Cell cell6 = row.createCell(6);
                    cell6.setCellValue(s.getPhoneNumber() != null ? s.getPhoneNumber() : "");
                    cell6.setCellStyle(centerStyle);

                    Cell cell7 = row.createCell(7);
                    cell7.setCellValue(s.getMessage() != null ? s.getMessage() : "Đã tạo tài khoản");
                    cell7.setCellStyle(dataStyle);
                }
            }

            int[] colWidths = {2200, 7000, 6500, 5200, 4200, 3800, 4800, 6500};
            for (int i = 0; i < colWidths.length; i++) {
                sheet.setColumnWidth(i, colWidths[i]);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    // ─────────────────────── CÁC THUẬT TOÁN BỔ TRỢ & ZERO-COLLISION ───────────────────────

    /**
     * Sinh tên đăng nhập duy nhất không trùng lặp (kiểm tra DB + Reservation Cache).
     */
    private String generateUniqueUsername(String fullName, String classSlug, int order,
                                         String studentCode, String dobStr, String scheme, Set<String> currentBatch) {
        String base;
        if ("STUDENT_CODE".equalsIgnoreCase(scheme) && studentCode != null && !studentCode.trim().isEmpty()) {
            base = "hs_" + toSlug(studentCode);
        } else if ("NAME_CLASS".equalsIgnoreCase(scheme)) {
            base = generateNameClassUsername(fullName, classSlug);
        } else if ("CLASS_ORDER".equalsIgnoreCase(scheme)) {
            base = String.format("hs_%s_%02d", classSlug, order);
        } else {
            // Mặc định (NAME_DOB): [ten].[viet_tat_ho_dem].[ddMMyy] (VD: ngoc.tb.150818)
            base = generateNameDobUsername(fullName, dobStr);
        }

        String candidate = base;
        int counter = 1;
        while (isUsernameTaken(candidate, currentBatch)) {
            counter++;
            candidate = base + "_" + counter;
        }

        // Giữ chỗ trong cache tạm thời
        reservationCache.put(candidate.toLowerCase(Locale.ROOT), System.currentTimeMillis() + RESERVATION_TTL_MS);
        return candidate;
    }

    private boolean isUsernameTaken(String username, Set<String> currentBatch) {
        String lower = username.toLowerCase(Locale.ROOT);
        if (currentBatch.contains(lower)) {
            return true;
        }
        if (userRepository.existsById(username)) {
            return true;
        }
        Long expiry = reservationCache.get(lower);
        if (expiry != null) {
            if (System.currentTimeMillis() < expiry) {
                return true;
            } else {
                reservationCache.remove(lower);
            }
        }
        return false;
    }

    /**
     * Sinh mật khẩu ban đầu: theo Ngày sinh (ddMMyyyy) hoặc mật khẩu cố định (123456).
     */
    private String generatePassword(String dobStr, String defaultPassword) {
        if (dobStr != null && !dobStr.trim().isEmpty()) {
            String digits = dobStr.replaceAll("\\D", "");
            if (digits.length() == 8) {
                return digits; // ddMMyyyy
            }
        }
        if (defaultPassword != null && defaultPassword.trim().length() >= 6) {
            return defaultPassword.trim();
        }
        return "123456";
    }

    /**
     * Sinh username theo cú pháp: [ten].[viettatho].[ddMMyy] (VD: ngoc.tb.150818).
     * Không phụ thuộc lớp/khối để giữ nguyên tài khoản khi học sinh lên lớp.
     */
    private String generateNameDobUsername(String fullName, String dobStr) {
        String namePart = generateNameShortSlug(fullName);
        if (dobStr != null && !dobStr.trim().isEmpty()) {
            String digits = dobStr.replaceAll("\\D", "");
            if (digits.length() == 8) {
                // ddMMyyyy -> ddMMyy
                String ddMMyy = digits.substring(0, 4) + digits.substring(6, 8);
                return namePart + "." + ddMMyy;
            }
        }
        return namePart;
    }

    private String generateNameShortSlug(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return toSlug(parts[0]);
        }
        String firstName = toSlug(parts[parts.length - 1]);
        StringBuilder initials = new StringBuilder();
        for (int i = 0; i < parts.length - 1; i++) {
            String p = toSlug(parts[i]);
            if (!p.isEmpty()) {
                initials.append(p.charAt(0));
            }
        }
        return initials.length() > 0 ? (firstName + "." + initials.toString()) : firstName;
    }

    /**
     * Sinh username theo cú pháp: [ten].[viettatho].[tenlop] (VD: an.nv.9a1).
     */
    private String generateNameClassUsername(String fullName, String classSlug) {
        return generateNameShortSlug(fullName) + "." + classSlug;
    }

    private String toSlug(String input) {
        if (input == null) return "";
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD);
        String withoutDiacritics = normalized.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return withoutDiacritics.replaceAll("[^a-zA-Z0-9]", "").toLowerCase(Locale.ROOT);
    }

    private String normalizeForComparison(String input) {
        if (input == null) return "";
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String cleanAndCapitalizeFullName(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" ");
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) {
                sb.append(p.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.toString();
    }

    private boolean isFooterOrIgnoredRow(String text) {
        String lower = normalizeForComparison(text);
        return lower.contains("tong so") || lower.contains("giao vien")
                || lower.contains("chu nhiem") || lower.contains("hieu truong")
                || lower.contains("ngay thang") || lower.contains("ky ten");
    }

    private HeaderMapping findHeaderMapping(Sheet sheet, DataFormatter formatter) {
        int maxScanRows = Math.min(sheet.getLastRowNum(), 15);
        for (int r = 0; r <= maxScanRows; r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;

            String firstCell = normalizeForComparison(cellValue(row.getCell(0), formatter));
            if (firstCell.contains("huong dan") || firstCell.contains("danh sach hoc sinh") || firstCell.length() > 50) {
                continue;
            }

            HeaderMapping mapping = new HeaderMapping();
            mapping.headerRowIndex = r;
            int matchCount = 0;

            for (int c = 0; c < row.getLastCellNum(); c++) {
                String val = normalizeForComparison(cellValue(row.getCell(c), formatter));
                if (val.isEmpty() || val.length() > 50) continue;

                if (val.contains("ho va ten") || val.contains("ho ten") || val.equals("ten hoc sinh")) {
                    mapping.colFullName = c;
                    matchCount++;
                } else if (val.equals("ho va dem") || val.equals("ho dem") || val.equals("ho")) {
                    mapping.colLastName = c;
                    matchCount++;
                } else if (val.equals("ten")) {
                    mapping.colFirstName = c;
                    matchCount++;
                } else if (val.contains("ngay sinh") || val.contains("dob") || val.equals("ns")) {
                    mapping.colDob = c;
                    matchCount++;
                } else if (val.contains("gioi tinh") || val.contains("phai")) {
                    mapping.colGender = c;
                    matchCount++;
                } else if (val.contains("ma hoc sinh") || val.contains("ma hs") || val.contains("dinh danh") || val.contains("ma so")) {
                    mapping.colCode = c;
                    matchCount++;
                } else if (val.contains("dien thoai") || val.contains("sdt") || val.contains("phone")) {
                    mapping.colPhone = c;
                    matchCount++;
                } else if (val.contains("email") || val.contains("thu dien tu")) {
                    mapping.colEmail = c;
                    matchCount++;
                } else if (val.equals("stt") || val.contains("so thu tu")) {
                    mapping.colOrder = c;
                    matchCount++;
                }
            }

            boolean hasName = mapping.colFullName >= 0 || (mapping.colLastName >= 0 && mapping.colFirstName >= 0);
            if (hasName && matchCount >= 2) {
                return mapping;
            }
        }
        return null;
    }

    private String extractFullName(Row row, HeaderMapping mapping, DataFormatter formatter) {
        if (mapping.colFullName >= 0) {
            return cellValue(row.getCell(mapping.colFullName), formatter).trim();
        } else if (mapping.colLastName >= 0 && mapping.colFirstName >= 0) {
            String last = cellValue(row.getCell(mapping.colLastName), formatter).trim();
            String first = cellValue(row.getCell(mapping.colFirstName), formatter).trim();
            return (last + " " + first).trim();
        }
        return null;
    }

    private String extractDob(Row row, int colDob, DataFormatter formatter) {
        if (colDob < 0) return "";
        Cell cell = row.getCell(colDob);
        if (cell == null) return "";

        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            Date date = cell.getDateCellValue();
            return new SimpleDateFormat("dd/MM/yyyy").format(date);
        }

        String raw = cellValue(cell, formatter).trim();
        if (raw.isEmpty()) return "";

        // Thử parse các định dạng thông dụng: yyyy-MM-dd, dd/MM/yyyy, dd-MM-yyyy
        String[] patterns = {"dd/MM/yyyy", "d/M/yyyy", "yyyy-MM-dd", "dd-MM-yyyy"};
        for (String p : patterns) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(p);
                sdf.setLenient(false);
                Date d = sdf.parse(raw);
                return new SimpleDateFormat("dd/MM/yyyy").format(d);
            } catch (Exception ignored) {}
        }
        return raw;
    }

    private String cellValue(Cell cell, DataFormatter formatter) {
        if (cell == null) return "";
        return formatter.formatCellValue(cell).trim();
    }

    private void cleanExpiredReservations() {
        long now = System.currentTimeMillis();
        reservationCache.entrySet().removeIf(e -> e.getValue() < now);
    }

    private void setBorder(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private static class HeaderMapping {
        int headerRowIndex = -1;
        int colFullName = -1;
        int colLastName = -1;
        int colFirstName = -1;
        int colDob = -1;
        int colGender = -1;
        int colCode = -1;
        int colPhone = -1;
        int colEmail = -1;
        int colOrder = -1;
    }
}
