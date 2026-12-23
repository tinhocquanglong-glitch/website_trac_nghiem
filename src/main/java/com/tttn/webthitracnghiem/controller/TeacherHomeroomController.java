package com.tttn.webthitracnghiem.controller;



import com.tttn.webthitracnghiem.model.Role;

import com.tttn.webthitracnghiem.model.School;

import com.tttn.webthitracnghiem.model.StudentTrackingClass;

import com.tttn.webthitracnghiem.model.User;

import com.tttn.webthitracnghiem.repository.SchoolRepository;

import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;

import com.tttn.webthitracnghiem.repository.UserRepository;

import com.tttn.webthitracnghiem.service.IRoleService;

import com.tttn.webthitracnghiem.service.IUserService;

import com.tttn.webthitracnghiem.service.StudentTrackingService;

import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.security.core.Authentication;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import org.springframework.stereotype.Controller;

import org.springframework.transaction.annotation.Transactional;

import org.springframework.ui.Model;

import org.springframework.web.bind.annotation.*;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.text.Collator;

import java.util.Locale;



import java.util.*;
import java.nio.charset.StandardCharsets;
import com.tttn.webthitracnghiem.model.StudentImportExecutionResponse;
import com.tttn.webthitracnghiem.model.StudentImportPreviewResponse;
import com.tttn.webthitracnghiem.model.StudentImportRow;
import com.tttn.webthitracnghiem.service.StudentAccountExcelImportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;



@Controller

@RequestMapping("/teacher/homeroom")

public class TeacherHomeroomController {



    @Autowired

    private StudentTrackingClassRepository trackingClassRepository;



    @Autowired

    private SchoolRepository schoolRepository;



    @Autowired

    private UserRepository userRepository;



    @Autowired

    private IUserService userService;



    @Autowired

    private IRoleService roleService;



    @Autowired

    private StudentTrackingService trackingService;

    @Autowired
    private StudentAccountExcelImportService studentAccountExcelImportService;



    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();



    @GetMapping

    @Transactional(readOnly = true)

    public String index(@RequestParam(required = false) Integer schoolId,

                        @RequestParam(required = false) Integer grade,

                        @RequestParam(required = false) Integer classId,

                        @RequestParam(defaultValue = "") String keyword,

                        @RequestParam(name = "address", defaultValue = "") String addressKeyword,

                        @RequestParam(name = "sort", defaultValue = "name_asc") String sort,

                        Model model) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth == null || !auth.isAuthenticated()) {

            return "redirect:/login";

        }



        User currentUser = userService.findById(auth.getName());

        if (currentUser == null) {

            return "redirect:/login";

        }



        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));

        boolean isSchoolAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));

        boolean isTeacher = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_TEACHER"));



        model.addAttribute("isAdmin", isAdmin);

        model.addAttribute("isSchoolAdmin", isSchoolAdmin);

        model.addAttribute("isTeacher", isTeacher);

        model.addAttribute("currentUser", currentUser);

        model.addAttribute("keyword", keyword);

        addressKeyword = addressKeyword == null ? "" : addressKeyword.trim();

        model.addAttribute("addressKeyword", addressKeyword);



        School targetSchool = null;

        List<School> allSchools = new ArrayList<>();

        Map<Integer, List<StudentTrackingClass>> classesByGrade = new TreeMap<>((g1, g2) -> {

            if (g1.equals(g2)) return 0;

            if (g1 == 0) return 1;

            if (g2 == 0) return -1;

            return g1.compareTo(g2);

        });

        List<StudentTrackingClass> availableClasses = new ArrayList<>();

        StudentTrackingClass selectedClass = null;

        List<User> students = new ArrayList<>();

        List<User> unassignedStudents = new ArrayList<>();



        if (isAdmin) {

            // ADMIN TOÀN QUYỀN: Xem theo Trường -> Khối -> Lớp -> Học sinh

            List<School> activeSchools = schoolRepository.findAllByActiveTrueOrderByNameAsc();

            if (!addressKeyword.isEmpty()) {

                for (School school : activeSchools) {

                    if (SchoolAddressMatcher.matches(school, addressKeyword)) {

                        allSchools.add(school);

                    }

                }

            }

            model.addAttribute("allSchools", allSchools);



            if (schoolId != null) {

                targetSchool = (addressKeyword.isEmpty() ? activeSchools : allSchools).stream()

                        .filter(school -> school.getId().equals(schoolId))

                        .findFirst()

                        .orElse(null);

            }



            if (targetSchool != null) {

                availableClasses = trackingClassRepository.findBySchoolIdOrderBySchoolYearDescClassNameAsc(targetSchool.getId());

                StudentTrackingService.sortClassesNatural(availableClasses);

                for (StudentTrackingClass c : availableClasses) {

                    int g = c.getGrade() != null ? c.getGrade() : 0;

                    classesByGrade.computeIfAbsent(g, k -> new ArrayList<>()).add(c);

                }



                if (classId != null) {

                    for (StudentTrackingClass c : availableClasses) {

                        if (c.getId().equals(classId)) {

                            selectedClass = c;

                            break;

                        }

                    }

                }

                if (selectedClass == null && !availableClasses.isEmpty()) {

                    // Nếu có chỉ định grade thì chọn lớp đầu tiên của grade đó

                    if (grade != null && classesByGrade.containsKey(grade) && !classesByGrade.get(grade).isEmpty()) {

                        selectedClass = classesByGrade.get(grade).get(0);

                    } else {

                        selectedClass = availableClasses.get(0);

                    }

                }

            }



        } else if (isSchoolAdmin) {

            // HIỆU TRƯỞNG: Cố định trường mình, quản lý Khối -> Lớp -> Học sinh

            targetSchool = currentUser.getSchool();

            if (targetSchool == null && currentUser.getTrackingClass() != null) {

                targetSchool = currentUser.getTrackingClass().getSchool();

            }

            if (targetSchool == null) {

                List<School> activeSchools = schoolRepository.findAllByActiveTrueOrderByNameAsc();

                for (School s : activeSchools) {

                    if (currentUser.getId() != null && s.getName() != null &&

                            currentUser.getId().toLowerCase().contains(s.getName().toLowerCase().replaceAll("[^a-z0-9]", ""))) {

                        targetSchool = s;

                        break;

                    }

                }

                if (targetSchool == null && !activeSchools.isEmpty()) {

                    targetSchool = activeSchools.get(0);

                }

            }

            if (targetSchool != null) {

                availableClasses = trackingClassRepository.findBySchoolIdOrderBySchoolYearDescClassNameAsc(targetSchool.getId());

                StudentTrackingService.sortClassesNatural(availableClasses);

                for (StudentTrackingClass c : availableClasses) {

                    int g = c.getGrade() != null ? c.getGrade() : 0;

                    classesByGrade.computeIfAbsent(g, k -> new ArrayList<>()).add(c);

                }



                if (classId != null) {

                    for (StudentTrackingClass c : availableClasses) {

                        if (c.getId().equals(classId)) {

                            selectedClass = c;

                            break;

                        }

                    }

                }

                if (selectedClass == null && !availableClasses.isEmpty()) {

                    if (grade != null && classesByGrade.containsKey(grade) && !classesByGrade.get(grade).isEmpty()) {

                        selectedClass = classesByGrade.get(grade).get(0);

                    } else {

                        selectedClass = availableClasses.get(0);

                    }

                }

            }



        } else {

            // GIÁO VIÊN CHỦ NHIỆM: Xem các lớp do chính mình chủ nhiệm

            availableClasses = trackingClassRepository.findByHomeroomTeacherIdOrderBySchoolYearDescClassNameAsc(currentUser.getId());

            StudentTrackingService.sortClassesNatural(availableClasses);

            for (StudentTrackingClass c : availableClasses) {

                int g = c.getGrade() != null ? c.getGrade() : 0;

                classesByGrade.computeIfAbsent(g, k -> new ArrayList<>()).add(c);

            }

            if (classId != null) {

                for (StudentTrackingClass c : availableClasses) {

                    if (c.getId().equals(classId)) {

                        selectedClass = c;

                        break;

                    }

                }

            }

            if (selectedClass == null && !availableClasses.isEmpty()) {

                selectedClass = availableClasses.get(0);

            }

            if (selectedClass != null) {

                targetSchool = selectedClass.getSchool();

            } else if (currentUser.getSchool() != null) {

                targetSchool = currentUser.getSchool();

            }

        }



        for (List<StudentTrackingClass> list : classesByGrade.values()) {

            StudentTrackingService.sortClassesNatural(list);

        }



        // Lấy danh sách học sinh của lớp được chọn

        if (selectedClass != null) {

            students = userRepository.findStudentsByClassIdAndKeyword(selectedClass.getId(), keyword.trim());

            sortStudents(students, sort);

            int schId = (selectedClass.getSchool() != null) ? selectedClass.getSchool().getId()

                    : (targetSchool != null ? targetSchool.getId() : 0);

            if (schId > 0) {

                unassignedStudents = userRepository.findUnassignedStudentsBySchool(schId);

            } else {

                unassignedStudents = userRepository.findAllUnassignedStudents();

            }

            sortStudents(unassignedStudents, "name_asc");

        }



        model.addAttribute("targetSchool", targetSchool);

        model.addAttribute("classesByGrade", classesByGrade);

        model.addAttribute("selectedGrade", selectedClass != null ? selectedClass.getGrade() : grade);

        model.addAttribute("availableClasses", availableClasses);

        model.addAttribute("selectedClass", selectedClass);

        model.addAttribute("currentSort", sort);

        model.addAttribute("students", students);

        model.addAttribute("totalStudents", students.size());

        model.addAttribute("unassignedStudents", unassignedStudents);



        return "teacher/homeroom";

    }



    @PostMapping("/create-student")

    public String createStudent(@RequestParam Integer classId,

                                @RequestParam String username,

                                @RequestParam String fullName,

                                @RequestParam(required = false) String email,

                                @RequestParam String password,

                                @RequestParam(required = false) String phoneNumber,

                                RedirectAttributes redirectAttributes) {

        if (!hasManagePermission(classId)) {

            redirectAttributes.addFlashAttribute("error", "Bạn không có quyền quản lý lớp học này.");

            return "redirect:/teacher/homeroom";

        }



        String cleanUsername = (username != null) ? username.trim() : "";

        String cleanFullName = (fullName != null) ? fullName.trim() : "";

        if (cleanUsername.isEmpty() || cleanFullName.isEmpty() || password == null

                || password.trim().length() < 6) {

            redirectAttributes.addFlashAttribute("error", "Vui lòng nhập đầy đủ thông tin: Tên đăng nhập, họ tên và mật khẩu.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        if (userService.isActiveUser(cleanUsername)) {

            redirectAttributes.addFlashAttribute("error", "Tài khoản '" + cleanUsername + "' đã tồn tại trên hệ thống!");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        String studentEmail = (email != null && !email.trim().isEmpty())

                ? email.trim().toLowerCase(Locale.ROOT)

                : (cleanUsername.toLowerCase(Locale.ROOT) + "@student.school.vn");

        if (!isValidEmail(studentEmail)) {

            redirectAttributes.addFlashAttribute("error", "Email khong dung dinh dang.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }

        if (userService.isActiveEmail(studentEmail, cleanUsername)) {

            studentEmail = cleanUsername.toLowerCase(Locale.ROOT) + "_" + System.currentTimeMillis() + "@student.school.vn";

        }



        StudentTrackingClass trackingClass = trackingClassRepository.findById(classId).orElse(null);

        if (trackingClass == null) {

            redirectAttributes.addFlashAttribute("error", "Lớp học không tồn tại.");

            return "redirect:/teacher/homeroom";

        }



        User student = new User();

        student.setId(cleanUsername);

        student.setPassWord(passwordEncoder.encode(password.trim()));

        student.setRePassWord(student.getPassWord());

        student.setFullName(cleanFullName);

        student.setEmail(studentEmail);

        String studentPhone = (phoneNumber != null && !phoneNumber.trim().isEmpty())

                ? phoneNumber.trim() : "0900000000";

        if (!studentPhone.matches("^((\\(84\\)\\+)|(0))[1-9][\\d]{8}$")) {

            redirectAttributes.addFlashAttribute("error", "So dien thoai khong dung dinh dang.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }

        student.setPhoneNumber(studentPhone);

        student.setAddress("Học sinh lớp " + trackingClass.getClassName());

        student.setImg("/img/avatar/default.jpg");

        student.setCreateDate(new java.sql.Date(System.currentTimeMillis()));

        student.setSchool(trackingClass.getSchool());

        student.setTrackingClass(trackingClass);



        if (trackingClass.getGrade() != null) {

            int g = trackingClass.getGrade();

            if (g <= 5) student.setSchoolLevel(1);

            else if (g <= 9) student.setSchoolLevel(2);

            else student.setSchoolLevel(3);

        }



        Role roleStudent = roleService.findByName("ROLE_USER");

        if (roleStudent == null) {

            redirectAttributes.addFlashAttribute("error", "He thong chua co role hoc sinh.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }

        student.setRoles(Set.of(roleStudent));

        try {

            if (userService.userExists(cleanUsername)) {

                User existing = userService.findById(cleanUsername);

                userService.reactivateUser(existing, student, student.getPassWord(), student.getRoles());

            } else {

                userService.save(student);

            }

        } catch (RuntimeException ex) {

            redirectAttributes.addFlashAttribute("error", "Khong the tao tai khoan. Vui long kiem tra lai thong tin va thu lai.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        try {

            trackingService.addStudent(classId, cleanFullName);

        } catch (Exception ignored) {}



        redirectAttributes.addFlashAttribute("message", "Đã cấp tài khoản học sinh [" + cleanUsername + "] thành công vào lớp " + trackingClass.getClassName() + "!");

        return "redirect:/teacher/homeroom?classId=" + classId;

    }



    @PostMapping("/add-student")

    public String addExistingStudent(@RequestParam Integer classId,

                                     @RequestParam String studentUsername,

                                     RedirectAttributes redirectAttributes) {

        if (!hasManagePermission(classId)) {

            redirectAttributes.addFlashAttribute("error", "Bạn không có quyền quản lý lớp học này.");

            return "redirect:/teacher/homeroom";

        }



        User student = userService.findById(studentUsername != null ? studentUsername.trim() : "");

        if (student == null) {

            redirectAttributes.addFlashAttribute("error", "Không tìm thấy tài khoản học sinh.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        if (student.getTrackingClass() != null && !student.getTrackingClass().getId().equals(classId)) {

            redirectAttributes.addFlashAttribute("error", "Học sinh [" + student.getFullName() + "] đã thuộc lớp " + student.getTrackingClass().getClassName() + "!");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        StudentTrackingClass trackingClass = trackingClassRepository.findById(classId).orElse(null);

        if (trackingClass == null) {

            redirectAttributes.addFlashAttribute("error", "Lớp học không tồn tại.");

            return "redirect:/teacher/homeroom";

        }



        student.setTrackingClass(trackingClass);

        if (trackingClass.getSchool() != null) {

            student.setSchool(trackingClass.getSchool());

        }

        if (trackingClass.getGrade() != null) {

            int g = trackingClass.getGrade();

            if (g <= 5) student.setSchoolLevel(1);

            else if (g <= 9) student.setSchoolLevel(2);

            else student.setSchoolLevel(3);

        }

        userService.save(student);



        try {

            trackingService.addStudent(classId, student.getFullName());

        } catch (Exception ignored) {}



        redirectAttributes.addFlashAttribute("message", "Đã tiếp nhận học sinh [" + student.getFullName() + "] vào lớp " + trackingClass.getClassName() + " thành công!");

        return "redirect:/teacher/homeroom?classId=" + classId;

    }



    @PostMapping("/remove-student")

    public String removeStudent(@RequestParam Integer classId,

                                @RequestParam String studentUsername,

                                RedirectAttributes redirectAttributes) {

        if (!hasManagePermission(classId)) {

            redirectAttributes.addFlashAttribute("error", "Bạn không có quyền quản lý lớp học này.");

            return "redirect:/teacher/homeroom";

        }



        User student = userService.findById(studentUsername != null ? studentUsername.trim() : "");

        if (student == null) {

            redirectAttributes.addFlashAttribute("error", "Không tìm thấy học sinh.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        if (student.getTrackingClass() != null && student.getTrackingClass().getId().equals(classId)) {

            student.setTrackingClass(null);

            userService.save(student);

            redirectAttributes.addFlashAttribute("message", "Đã rút học sinh [" + student.getFullName() + "] khỏi lớp.");

        } else {

            redirectAttributes.addFlashAttribute("error", "Học sinh không thuộc lớp này.");

        }



        return "redirect:/teacher/homeroom?classId=" + classId;

    }



    @PostMapping("/reset-password")

    public String resetStudentPassword(@RequestParam Integer classId,

                                       @RequestParam String studentUsername,

                                       @RequestParam String newPassword,

                                       @RequestParam(required = false) String confirmPassword,

                                       RedirectAttributes redirectAttributes) {

        if (!hasManagePermission(classId)) {

            redirectAttributes.addFlashAttribute("error", "Bạn không có quyền quản lý lớp học này.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        User student = userService.findById(studentUsername != null ? studentUsername.trim() : "");

        if (student == null) {

            redirectAttributes.addFlashAttribute("error", "Không tìm thấy học sinh.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        if (student.getTrackingClass() == null || !student.getTrackingClass().getId().equals(classId)) {

            redirectAttributes.addFlashAttribute("error", "Học sinh không thuộc lớp này.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        if (newPassword == null || newPassword.trim().length() < 6) {

            redirectAttributes.addFlashAttribute("error", "Mật khẩu mới phải có ít nhất 6 ký tự.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        if (confirmPassword != null && !confirmPassword.trim().isEmpty() && !newPassword.trim().equals(confirmPassword.trim())) {

            redirectAttributes.addFlashAttribute("error", "Mật khẩu xác nhận không khớp với mật khẩu mới.");

            return "redirect:/teacher/homeroom?classId=" + classId;

        }



        student.setPassWord(passwordEncoder.encode(newPassword.trim()));

        student.setRePassWord(student.getPassWord());

        userService.save(student);



        redirectAttributes.addFlashAttribute("message", "Đã cấp lại mật khẩu thành công cho học sinh " + student.getFullName() + " (@" + student.getId() + ")!");

        return "redirect:/teacher/homeroom?classId=" + classId;

    }



    @GetMapping("/student-template")
    public ResponseEntity<byte[]> downloadStudentTemplate(@RequestParam(required = false) Integer classId) {
        try {
            byte[] bytes = studentAccountExcelImportService.generateTemplate(classId);
            String filename = "Mau_Danh_Sach_Hoc_Sinh.xlsx";
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                    .body(bytes);
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/import-students-preview")
    @ResponseBody
    public ResponseEntity<StudentImportPreviewResponse> previewStudentImport(
            @RequestParam("file") MultipartFile file,
            @RequestParam("classId") Integer classId,
            @RequestParam(value = "usernameScheme", defaultValue = "NAME_DOB") String usernameScheme,
            @RequestParam(value = "defaultPassword", defaultValue = "123456") String defaultPassword) {
        if (!hasManagePermission(classId)) {
            StudentImportPreviewResponse res = new StudentImportPreviewResponse();
            res.setSuccess(false);
            res.setMessage("Bạn không có quyền quản lý lớp học này.");
            return ResponseEntity.status(403).body(res);
        }
        if (file == null || file.isEmpty()) {
            StudentImportPreviewResponse res = new StudentImportPreviewResponse();
            res.setSuccess(false);
            res.setMessage("Vui lòng chọn file Excel để tải lên.");
            return ResponseEntity.badRequest().body(res);
        }
        try {
            StudentImportPreviewResponse preview = studentAccountExcelImportService.previewImport(file, classId, usernameScheme, defaultPassword);
            return ResponseEntity.ok(preview);
        } catch (Exception ex) {
            StudentImportPreviewResponse res = new StudentImportPreviewResponse();
            res.setSuccess(false);
            res.setMessage("Lỗi đọc file: " + ex.getMessage());
            return ResponseEntity.badRequest().body(res);
        }
    }

    @PostMapping("/import-students-execute")
    @ResponseBody
    public ResponseEntity<StudentImportExecutionResponse> executeStudentImport(
            @RequestParam("file") MultipartFile file,
            @RequestParam("classId") Integer classId,
            @RequestParam(value = "usernameScheme", defaultValue = "NAME_DOB") String usernameScheme,
            @RequestParam(value = "defaultPassword", defaultValue = "123456") String defaultPassword) {
        if (!hasManagePermission(classId)) {
            StudentImportExecutionResponse res = new StudentImportExecutionResponse();
            res.setSuccess(false);
            res.setMessage("Bạn không có quyền quản lý lớp học này.");
            return ResponseEntity.status(403).body(res);
        }
        if (file == null || file.isEmpty()) {
            StudentImportExecutionResponse res = new StudentImportExecutionResponse();
            res.setSuccess(false);
            res.setMessage("Vui lòng chọn file Excel để tải lên.");
            return ResponseEntity.badRequest().body(res);
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String operator = auth != null ? auth.getName() : "gvcn";
        try {
            StudentImportExecutionResponse result = studentAccountExcelImportService.executeImport(file, classId, usernameScheme, defaultPassword, operator);
            return ResponseEntity.ok(result);
        } catch (Exception ex) {
            StudentImportExecutionResponse res = new StudentImportExecutionResponse();
            res.setSuccess(false);
            res.setMessage("Lỗi tạo tài khoản: " + ex.getMessage());
            return ResponseEntity.badRequest().body(res);
        }
    }

    @PostMapping("/export-imported-credentials")
    public ResponseEntity<byte[]> exportImportedCredentials(@RequestBody Map<String, Object> payload) {
        try {
            String className = (String) payload.getOrDefault("className", "Lop");
            List<Map<String, Object>> studentsRaw = (List<Map<String, Object>>) payload.get("students");
            List<StudentImportRow> rows = new ArrayList<>();
            if (studentsRaw != null) {
                for (Map<String, Object> map : studentsRaw) {
                    StudentImportRow r = new StudentImportRow();
                    r.setFullName((String) map.get("fullName"));
                    r.setGeneratedUsername((String) map.get("generatedUsername"));
                    r.setGeneratedPassword((String) map.get("generatedPassword"));
                    r.setDob((String) map.get("dob"));
                    r.setGender((String) map.get("gender"));
                    r.setPhoneNumber((String) map.get("phoneNumber"));
                    r.setMessage((String) map.get("message"));
                    rows.add(r);
                }
            }
            byte[] bytes = studentAccountExcelImportService.generateCredentialReport(className, rows);
            String filename = "Tai_Khoan_Hoc_Sinh_" + className.replace(" ", "_") + ".xlsx";
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                    .body(bytes);
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().build();
        }
    }

    private boolean isValidEmail(String email) {

        return email != null && email.matches("^[A-Za-z0-9][A-Za-z0-9_.-]*@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$");

    }



    private boolean hasManagePermission(Integer classId) {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth == null || !auth.isAuthenticated()) return false;

        boolean isAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));

        if (isAdmin) return true;



        User currentUser = userService.findById(auth.getName());

        if (currentUser == null) return false;



        StudentTrackingClass trackingClass = trackingClassRepository.findById(classId).orElse(null);

        if (trackingClass == null) return false;



        boolean isSchoolAdmin = auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"));

        if (isSchoolAdmin && currentUser.getSchool() != null && trackingClass.getSchool() != null

                && currentUser.getSchool().getId().equals(trackingClass.getSchool().getId())) {

            return true;

        }



        return trackingClass.getHomeroomTeacher() != null

                && trackingClass.getHomeroomTeacher().getId().equals(currentUser.getId());

    }

    /**
     * Sắp xếp danh sách học sinh theo chuẩn Alpha tiếng Việt:
     * - name_asc (mặc định): Theo Tên A -> Z; nếu trùng Tên thì xét Họ & Tên đệm A -> Z.
     * - name_desc: Theo Tên Z -> A.
     * - fullname_asc: Theo toàn bộ Họ và Tên A -> Z.
     * - id_asc: Theo tên đăng nhập / tài khoản A -> Z.
     */
    public static void sortStudents(List<User> studentList, String sort) {
        if (studentList == null || studentList.size() <= 1) return;
        Collator collator = Collator.getInstance(new Locale("vi", "VN"));
        collator.setStrength(Collator.SECONDARY);

        if ("name_desc".equalsIgnoreCase(sort)) {
            studentList.sort((u1, u2) -> {
                String n1 = u1 != null && u1.getFullName() != null ? u1.getFullName().trim() : "";
                String n2 = u2 != null && u2.getFullName() != null ? u2.getFullName().trim() : "";
                String first1 = extractFirstName(n1);
                String first2 = extractFirstName(n2);
                int cmp = collator.compare(first2, first1);
                if (cmp != 0) return cmp;
                return collator.compare(n2, n1);
            });
        } else if ("fullname_asc".equalsIgnoreCase(sort)) {
            studentList.sort((u1, u2) -> {
                String n1 = u1 != null && u1.getFullName() != null ? u1.getFullName().trim() : "";
                String n2 = u2 != null && u2.getFullName() != null ? u2.getFullName().trim() : "";
                return collator.compare(n1, n2);
            });
        } else if ("id_asc".equalsIgnoreCase(sort)) {
            studentList.sort((u1, u2) -> {
                String id1 = u1 != null && u1.getId() != null ? u1.getId().trim() : "";
                String id2 = u2 != null && u2.getId() != null ? u2.getId().trim() : "";
                return id1.compareToIgnoreCase(id2);
            });
        } else {
            // Mặc định (name_asc): Theo Tên A -> Z (chuẩn bảng điểm trường học)
            studentList.sort((u1, u2) -> {
                String n1 = u1 != null && u1.getFullName() != null ? u1.getFullName().trim() : "";
                String n2 = u2 != null && u2.getFullName() != null ? u2.getFullName().trim() : "";
                String first1 = extractFirstName(n1);
                String first2 = extractFirstName(n2);
                int cmp = collator.compare(first1, first2);
                if (cmp != 0) return cmp;
                return collator.compare(n1, n2);
            });
        }
    }

    public static String extractFirstName(String fullName) {
        if (fullName == null || fullName.isEmpty()) return "";
        String trimmed = fullName.trim();
        int lastSpace = trimmed.lastIndexOf(' ');
        if (lastSpace >= 0 && lastSpace < trimmed.length() - 1) {
            return trimmed.substring(lastSpace + 1);
        }
        return trimmed;
    }

}

