package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.StudentSemesterRecord;
import com.tttn.webthitracnghiem.model.StudentMonthlyRecord;
import com.tttn.webthitracnghiem.model.AttendanceStatus;
import com.tttn.webthitracnghiem.model.Result;
import com.tttn.webthitracnghiem.model.StudentSearchResult;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.TrackedStudent;
import com.tttn.webthitracnghiem.model.TrackingRowForm;
import com.tttn.webthitracnghiem.model.TrackingSheetForm;
import com.tttn.webthitracnghiem.repository.StudentSemesterRecordRepository;
import com.tttn.webthitracnghiem.repository.StudentMonthlyRecordRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.repository.TrackedStudentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class StudentTrackingService {
    private static final long MAX_IMPORT_BYTES = 5L * 1024 * 1024;
    private static final Pattern SCHOOL_YEAR_PATTERN = Pattern.compile("\\d{4}-\\d{4}");

    private final StudentTrackingClassRepository classRepository;
    private final TrackedStudentRepository studentRepository;
    private final StudentSemesterRecordRepository recordRepository;
    private final StudentMonthlyRecordRepository monthlyRecordRepository;
    private final StudentTrackingExcelParser excelParser;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.tttn.webthitracnghiem.repository.SchoolRepository schoolRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.tttn.webthitracnghiem.repository.UserRepository userRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.tttn.webthitracnghiem.repository.ResultRepository resultRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.tttn.webthitracnghiem.repository.ClassSubjectAssignmentRepository assignmentRepository;

    public StudentTrackingService(StudentTrackingClassRepository classRepository,
                                  TrackedStudentRepository studentRepository,
                                  StudentSemesterRecordRepository recordRepository,
                                  StudentMonthlyRecordRepository monthlyRecordRepository,
                                  StudentTrackingExcelParser excelParser) {
        this.classRepository = classRepository;
        this.studentRepository = studentRepository;
        this.recordRepository = recordRepository;
        this.monthlyRecordRepository = monthlyRecordRepository;
        this.excelParser = excelParser;
    }

    public static void sortClassesNatural(List<StudentTrackingClass> classes) {
        if (classes == null || classes.size() <= 1) return;
        classes.sort((c1, c2) -> {
            String y1 = c1.getSchoolYear() != null ? c1.getSchoolYear() : "";
            String y2 = c2.getSchoolYear() != null ? c2.getSchoolYear() : "";
            int cmpYear = y2.compareTo(y1);
            if (cmpYear != 0) return cmpYear;

            int g1 = c1.getGrade() != null ? c1.getGrade() : 999;
            int g2 = c2.getGrade() != null ? c2.getGrade() : 999;
            if (g1 != g2) return Integer.compare(g1, g2);

            return naturalCompare(c1.getClassName(), c2.getClassName());
        });
    }

    public static int naturalCompare(String s1, String s2) {
        if (s1 == null && s2 == null) return 0;
        if (s1 == null) return -1;
        if (s2 == null) return 1;

        int i = 0, j = 0;
        while (i < s1.length() && j < s2.length()) {
            char c1 = s1.charAt(i);
            char c2 = s2.charAt(j);

            if (Character.isDigit(c1) && Character.isDigit(c2)) {
                int start1 = i;
                while (i < s1.length() && Character.isDigit(s1.charAt(i))) i++;
                int start2 = j;
                while (j < s2.length() && Character.isDigit(s2.charAt(j))) j++;

                try {
                    long n1 = Long.parseLong(s1.substring(start1, i));
                    long n2 = Long.parseLong(s2.substring(start2, j));
                    if (n1 != n2) {
                        return Long.compare(n1, n2);
                    }
                } catch (NumberFormatException ignored) {
                    int c = s1.substring(start1, i).compareTo(s2.substring(start2, j));
                    if (c != 0) return c;
                }
            } else {
                int cmp = Character.compare(Character.toLowerCase(c1), Character.toLowerCase(c2));
                if (cmp != 0) return cmp;
                i++;
                j++;
            }
        }
        return Integer.compare(s1.length(), s2.length());
    }

    @Transactional(readOnly = true)
    public List<StudentTrackingClass> listClasses() {
        List<StudentTrackingClass> list = new ArrayList<>(classRepository.findAllByOrderBySchoolYearDescClassNameAsc());
        sortClassesNatural(list);
        return list;
    }

    @Transactional(readOnly = true)
    public List<StudentTrackingClass> listClassesForSchool(Integer schoolId) {
        if (schoolId == null) {
            return listClasses();
        }
        List<StudentTrackingClass> list = new ArrayList<>(classRepository.findBySchoolIdOrderBySchoolYearDescClassNameAsc(schoolId));
        sortClassesNatural(list);
        return list;
    }

    @Transactional(readOnly = true)
    public List<StudentTrackingClass> listClassesForSchoolAndGrade(Integer schoolId, Integer grade) {
        if (schoolId == null) {
            return listClasses();
        }
        if (grade == null) {
            return listClassesForSchool(schoolId);
        }
        List<StudentTrackingClass> list = new ArrayList<>(classRepository.findBySchoolIdAndGradeOrderByClassNameAsc(schoolId, grade));
        sortClassesNatural(list);
        return list;
    }

    @Transactional(readOnly = true)
    public List<StudentTrackingClass> listClassesWithoutSchool() {
        List<StudentTrackingClass> list = new ArrayList<>(classRepository.findBySchoolIdIsNullOrderBySchoolYearDescClassNameAsc());
        sortClassesNatural(list);
        return list;
    }

    @Transactional(readOnly = true)
    public long countClassesForSchool(Integer schoolId) {
        return schoolId == null ? 0L : classRepository.countBySchoolId(schoolId);
    }

    @Transactional(readOnly = true)
    public long countClassesForSchoolAndGrade(Integer schoolId, Integer grade) {
        return schoolId == null || grade == null
                ? 0L
                : classRepository.countBySchoolIdAndGrade(schoolId, grade);
    }

    @Transactional(readOnly = true)
    public List<StudentTrackingClass> listClassesForTeacher(String teacherId, Integer schoolId) {
        if (teacherId == null) {
            return listClassesForSchool(schoolId);
        }
        List<StudentTrackingClass> classes = classRepository.findClassesByTeacherInvolved(teacherId);
        List<StudentTrackingClass> result;
        if (schoolId != null) {
            result = classes.stream()
                    .filter(c -> c.getSchool() != null && c.getSchool().getId().equals(schoolId))
                    .collect(Collectors.toList());
        } else {
            result = new ArrayList<>(classes);
        }
        sortClassesNatural(result);
        return result;
    }

    @Transactional(readOnly = true)
    public List<StudentSearchResult> searchStudents(String query, Integer classId) {
        String normalizedQuery = normalizeForSearch(query);
        if (normalizedQuery.isEmpty()) {
            return List.of();
        }
        List<TrackedStudent> students;
        if (classId == null) {
            students = studentRepository.findAllForSearch();
        } else {
            findClass(classId);
            students = studentRepository.findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId);
        }
        return students.stream()
                .filter(student -> normalizeForSearch(student.getFullName()).contains(normalizedQuery))
                .map(student -> new StudentSearchResult(
                        student.getId(), student.getTrackingClass().getId(), student.getFullName(),
                        student.getTrackingClass().getClassName(), student.getTrackingClass().getSchoolYear()))
                .sorted(Comparator.comparing(StudentSearchResult::getSchoolYear).reversed()
                        .thenComparing(StudentSearchResult::getClassName)
                        .thenComparing(StudentSearchResult::getFullName))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public StudentTrackingClass findClass(Integer classId) {
        return classRepository.findById(classId)
                .orElseThrow(() -> new IllegalArgumentException("Khong tim thay lop theo doi"));
    }

    @Transactional
    public StudentTrackingClass createClass(String className, String schoolYear) {
        return createClass(className, schoolYear, null, null, null);
    }

    @Transactional
    public StudentTrackingClass createClass(String className, String schoolYear, Integer grade, Integer schoolId, String homeroomTeacherId) {
        String cleanName = cleanRequired(className, 50, "Ten lop");
        String cleanYear = cleanRequired(schoolYear, 9, "Nam hoc");
        if (!SCHOOL_YEAR_PATTERN.matcher(cleanYear).matches()) {
            throw new IllegalArgumentException("Nam hoc phai co dang 2026-2027");
        }
        if (classRepository.findFirstBySchoolIdAndClassNameIgnoreCaseAndSchoolYear(schoolId, cleanName, cleanYear).isPresent()) {
            throw new IllegalArgumentException("Lop " + cleanName + " da ton tai trong truong o nam hoc " + cleanYear);
        }
        StudentTrackingClass trackingClass = new StudentTrackingClass();
        trackingClass.setClassName(cleanName);
        trackingClass.setSchoolYear(cleanYear);
        trackingClass.setGrade(grade);
        if (schoolId != null && schoolRepository != null) {
            schoolRepository.findById(schoolId).ifPresent(trackingClass::setSchool);
        }
        if (homeroomTeacherId != null && !homeroomTeacherId.trim().isEmpty() && userRepository != null) {
            userRepository.findById(homeroomTeacherId).ifPresent(trackingClass::setHomeroomTeacher);
        }
        return classRepository.save(trackingClass);
    }

    @Transactional
    public void updateClass(Integer classId, Integer grade, String homeroomTeacherId) {
        StudentTrackingClass trackingClass = findClass(classId);
        if (grade != null) {
            trackingClass.setGrade(grade);
        }
        if (homeroomTeacherId != null && userRepository != null) {
            if (homeroomTeacherId.trim().isEmpty()) {
                trackingClass.setHomeroomTeacher(null);
            } else {
                userRepository.findById(homeroomTeacherId).ifPresent(trackingClass::setHomeroomTeacher);
            }
        }
        classRepository.save(trackingClass);
    }

    /**
     * Cập nhật GVCN cho lớp. teacherId == null nghĩa là RÚT GVCN (chưa phân công).
     */
    @Transactional
    public void updateHomeroomTeacher(Integer classId, String teacherId) {
        StudentTrackingClass trackingClass = findClass(classId);
        if (teacherId == null || teacherId.trim().isEmpty()) {
            trackingClass.setHomeroomTeacher(null);
        } else {
            if (userRepository != null) {
                userRepository.findById(teacherId.trim()).ifPresent(trackingClass::setHomeroomTeacher);
            }
        }
        classRepository.save(trackingClass);
    }


    @Transactional
    public void deleteClass(Integer classId) {
        StudentTrackingClass trackingClass = findClass(classId);
        trackingClass.setStatus(0);
        classRepository.save(trackingClass);

        // Giải phóng học sinh trong lớp thành học sinh tự do (class_id = NULL)
        if (userRepository != null) {
            userRepository.clearClassForStudentsByClassId(classId);
        }
    }

    @Transactional
    public TrackedStudent addStudent(Integer classId, String fullName) {
        StudentTrackingClass trackingClass = findClass(classId);
        String cleanName = cleanRequired(fullName, 150, "Ho va ten");
        if (studentRepository.findFirstByTrackingClassIdAndFullNameIgnoreCase(classId, cleanName).isPresent()) {
            throw new IllegalArgumentException("Hoc sinh nay da co trong lop");
        }
        List<TrackedStudent> currentStudents = studentRepository
                .findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId);
        int nextOrder = currentStudents.stream()
                .map(TrackedStudent::getDisplayOrder)
                .filter(value -> value != null)
                .max(Integer::compareTo)
                .orElse(0) + 1;
        return studentRepository.save(newStudent(trackingClass, cleanName, nextOrder));
    }

    /**
     * Thêm học sinh vào sổ theo dõi nếu chưa có. Nếu đã có thì trả về học sinh hiện tại,
     * không ném ngoại lệ (tránh làm hỏng Transaction khi import hàng loạt).
     */
    @Transactional
    public TrackedStudent addStudentIfNotExists(Integer classId, String fullName) {
        if (classId == null || fullName == null || fullName.trim().isEmpty()) {
            return null;
        }
        StudentTrackingClass trackingClass = findClass(classId);
        String cleanName = cleanRequired(fullName, 150, "Ho va ten");
        Optional<TrackedStudent> existing = studentRepository.findFirstByTrackingClassIdAndFullNameIgnoreCase(classId, cleanName);
        if (existing.isPresent()) {
            return existing.get();
        }
        List<TrackedStudent> currentStudents = studentRepository
                .findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId);
        int nextOrder = currentStudents.stream()
                .map(TrackedStudent::getDisplayOrder)
                .filter(value -> value != null)
                .max(Integer::compareTo)
                .orElse(0) + 1;
        return studentRepository.save(newStudent(trackingClass, cleanName, nextOrder));
    }

    /**
     * Đồng bộ danh sách học sinh đang học trên web (ROLE_USER) của cùng trường
     * vào lớp theo dõi. Học sinh đã có trong lớp (trùng tên) sẽ bỏ qua.
     * @return số học sinh được thêm mới
     */
    @Transactional
    public SyncResult syncStudentsFromWeb(Integer classId, int schoolId, java.util.function.Supplier<List<com.tttn.webthitracnghiem.model.User>> studentSupplier) {
        StudentTrackingClass trackingClass = findClass(classId);
        List<com.tttn.webthitracnghiem.model.User> webStudents = studentSupplier.get();

        List<TrackedStudent> currentStudents = studentRepository
                .findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId);
        int nextOrder = currentStudents.stream()
                .map(TrackedStudent::getDisplayOrder)
                .filter(v -> v != null)
                .max(Integer::compareTo)
                .orElse(0) + 1;

        // Tạo set tên đã có (lowercase) để skip trùng
        Set<String> existingNames = currentStudents.stream()
                .map(s -> s.getFullName().trim().toLowerCase())
                .collect(Collectors.toSet());

        int added = 0;
        for (com.tttn.webthitracnghiem.model.User student : webStudents) {
            String name = student.getFullName() == null ? "" : student.getFullName().trim();
            if (name.isEmpty() || existingNames.contains(name.toLowerCase())) {
                continue;
            }
            studentRepository.save(newStudent(trackingClass, name, nextOrder++));
            existingNames.add(name.toLowerCase());
            added++;

            // Gán học sinh vào lớp trên website
            if (student.getTrackingClass() == null && userRepository != null) {
                userRepository.assignStudentToClass(student.getId(), trackingClass.getId());
                student.setTrackingClass(trackingClass);
            }
        }
        return new SyncResult(added, webStudents.size());
    }

    /** Kết quả đồng bộ học sinh */
    public static class SyncResult {
        private final int addedCount;
        private final int totalFromWeb;

        public SyncResult(int addedCount, int totalFromWeb) {
            this.addedCount = addedCount;
            this.totalFromWeb = totalFromWeb;
        }

        public int getAddedCount() { return addedCount; }
        public int getTotalFromWeb() { return totalFromWeb; }
    }


    @Transactional
    public void deleteStudent(Integer classId, Integer studentId) {
        TrackedStudent student = studentRepository.findById(studentId)
                .orElseThrow(() -> new IllegalArgumentException("Khong tim thay hoc sinh"));
        if (!student.getTrackingClass().getId().equals(classId)) {
            throw new IllegalArgumentException("Hoc sinh khong thuoc lop nay");
        }

        student.setStatus(0);
        studentRepository.save(student);

        // Giải phóng tài khoản User (nếu có) tương ứng thành học sinh tự do
        if (userRepository != null && student.getFullName() != null) {
            userRepository.clearClassForStudentByName(classId, student.getFullName().trim());
        }
    }

    @Transactional(readOnly = true)
    public TrackingSheetForm getSheet(Integer classId, int semester) {
        return getSheet(classId, semester, defaultMonth(semester));
    }

    @Transactional(readOnly = true)
    public TrackingSheetForm getSheet(Integer classId, int semester, int month) {
        return getSheet(classId, semester, month, null, null);
    }

    /**
     * Loads one grade book of the class. The homeroom book has no teacher and no
     * subject; a subject teacher's book is keyed by that teacher and subject, so the
     * two never share records. A subject book shows the homeroom attendance read-only.
     */
    @Transactional(readOnly = true)
    public TrackingSheetForm getSheet(Integer classId, int semester, int month, String teacherId, Integer subjectId) {
        validateMonth(semester, month);
        boolean homeroomBook = isHomeroomBook(teacherId, subjectId);
        findClass(classId);
        List<TrackedStudent> students = studentRepository
                .findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId);
        List<Integer> studentIds = students.stream().map(TrackedStudent::getId).collect(Collectors.toList());
        Map<Integer, StudentMonthlyRecord> monthlyRecords = new HashMap<>();
        Map<Integer, StudentMonthlyRecord> homeroomRecords = new HashMap<>();
        Map<Integer, StudentSemesterRecord> legacyRecords = new HashMap<>();
        if (!studentIds.isEmpty()) {
            monthlyRecords = bookRecordsByStudent(studentIds, semester, month, teacherId, subjectId);
            if (!homeroomBook) {
                homeroomRecords = bookRecordsByStudent(studentIds, semester, month, null, null);
            } else if (month == defaultMonth(semester)) {
                legacyRecords = recordRepository.findByStudentIdInAndSemester(studentIds, semester).stream()
                        .collect(Collectors.toMap(record -> record.getStudent().getId(), record -> record));
            }
        }

        TrackingSheetForm form = new TrackingSheetForm();
        form.setSemester(semester);
        form.setMonth(month);
        List<TrackingRowForm> rows = new ArrayList<>();
        for (TrackedStudent student : students) {
            TrackingRowForm row = new TrackingRowForm();
            row.setStudentId(student.getId());
            row.setFullName(student.getFullName());
            StudentMonthlyRecord monthlyRecord = monthlyRecords.get(student.getId());
            if (monthlyRecord != null) {
                copyRecordToRow(monthlyRecord, row);
            } else {
                StudentSemesterRecord legacyRecord = legacyRecords.get(student.getId());
                if (legacyRecord != null) {
                    copyRecordToRow(legacyRecord, row);
                }
            }
            if (!homeroomBook) {
                StudentMonthlyRecord homeroomRecord = homeroomRecords.get(student.getId());
                if (row.getAttendanceStatus() == null || row.getAttendanceStatus() == AttendanceStatus.NONE) {
                    if (homeroomRecord != null && homeroomRecord.getAttendanceStatus() != null) {
                        row.setAttendanceStatus(homeroomRecord.getAttendanceStatus());
                    }
                }
                if (row.getAttendanceDates() == null || row.getAttendanceDates().isBlank()) {
                    if (homeroomRecord != null && homeroomRecord.getAttendanceDates() != null) {
                        row.setAttendanceDates(homeroomRecord.getAttendanceDates());
                    }
                }
            }
            rows.add(row);
        }
        form.setRows(rows);
        return form;
    }

    @Transactional
    public void saveSheet(Integer classId, TrackingSheetForm form) {
        saveSheet(classId, form, null, null);
    }

    /**
     * Saves one grade book (see {@link #getSheet(Integer, int, int, String, Integer)}).
     * Only the homeroom book may rename students or change attendance.
     */
    @Transactional
    public void saveSheet(Integer classId, TrackingSheetForm form, String teacherId, Integer subjectId) {
        boolean homeroomBook = isHomeroomBook(teacherId, subjectId);
        if (form == null || form.getSemester() == null) {
            throw new IllegalArgumentException("Hoc ky khong hop le");
        }
        int semester = form.getSemester();
        int month = form.getMonth() == null ? defaultMonth(semester) : form.getMonth();
        validateMonth(semester, month);
        List<TrackingRowForm> rows = form.getRows() == null ? List.of() : form.getRows();
        Set<String> submittedNames = new HashSet<>();
        Set<Integer> submittedStudentIds = new HashSet<>();
        for (TrackingRowForm row : rows) {
            validateRow(row);
            if (!submittedStudentIds.add(row.getStudentId())) {
                throw new IllegalArgumentException("Danh sach co ma hoc sinh bi trung");
            }
            if (!submittedNames.add(nameKey(row.getFullName()))) {
                throw new IllegalArgumentException("Danh sach co hoc sinh trung ten");
            }
        }

        findClass(classId);
        Map<Integer, TrackedStudent> students = studentRepository
                .findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId).stream()
                .collect(Collectors.toMap(TrackedStudent::getId, student -> student));
        Map<Integer, StudentMonthlyRecord> records = new HashMap<>();
        if (!students.isEmpty()) {
            records = bookRecordsByStudent(new ArrayList<>(students.keySet()), semester, month, teacherId, subjectId);
        }
        List<TrackedStudent> changedStudents = new ArrayList<>();
        List<StudentMonthlyRecord> changedRecords = new ArrayList<>();
        for (TrackingRowForm row : rows) {
            TrackedStudent student = students.get(row.getStudentId());
            if (student == null) {
                throw new IllegalArgumentException("Danh sach co hoc sinh khong thuoc lop nay");
            }
            if (homeroomBook) {
                student.setFullName(cleanRequired(row.getFullName(), 150, "Ho va ten"));
                changedStudents.add(student);
            }

            StudentMonthlyRecord record = records.getOrDefault(student.getId(), new StudentMonthlyRecord());
            record.setStudent(student);
            record.setSemester(semester);
            record.setMonth(month);
            record.setTeacherId(teacherId);
            record.setSubjectId(subjectId);
            copyRowToRecord(row, record, true);
            changedRecords.add(record);
        }
        if (!changedStudents.isEmpty()) {
            studentRepository.saveAll(changedStudents);
        }
        monthlyRecordRepository.saveAll(changedRecords);
    }

    private boolean isHomeroomBook(String teacherId, Integer subjectId) {
        if ((teacherId == null) != (subjectId == null)) {
            throw new IllegalArgumentException("So bo mon phai co ca giao vien va mon hoc");
        }
        return teacherId == null;
    }

    /** Records of exactly one book; null teacher and subject select the homeroom book. */
    private Map<Integer, StudentMonthlyRecord> bookRecordsByStudent(List<Integer> studentIds, int semester, int month,
                                                                    String teacherId, Integer subjectId) {
        return monthlyRecordRepository
                .findByStudentIdInAndSemesterAndMonthAndTeacherIdAndSubjectId(studentIds, semester, month, teacherId, subjectId)
                .stream()
                .collect(Collectors.toMap(record -> record.getStudent().getId(), record -> record,
                        (first, duplicate) -> first));
    }

    @Transactional
    public ImportSummary importWorkbook(MultipartFile file, int semester) throws IOException {
        return importWorkbook(file, semester, defaultMonth(semester));
    }

    @Transactional
    public ImportSummary importWorkbook(MultipartFile file, int semester, int month) throws IOException {
        return importWorkbook(file, semester, month, null);
    }

    /** Imports into the given school's classes; a class with the same name in another school is never touched. */
    @Transactional
    public ImportSummary importWorkbook(MultipartFile file, int semester, int month, Integer schoolId) throws IOException {
        validateMonth(semester, month);
        validateUpload(file);
        List<StudentTrackingExcelParser.ImportedClass> importedClasses;
        try (var inputStream = file.getInputStream()) {
            importedClasses = excelParser.parse(inputStream);
        }
        com.tttn.webthitracnghiem.model.School school = schoolId == null || schoolRepository == null
                ? null : schoolRepository.findById(schoolId).orElse(null);

        int importedStudentCount = 0;
        for (StudentTrackingExcelParser.ImportedClass importedClass : importedClasses) {
            StudentTrackingClass trackingClass = classRepository
                    .findFirstBySchoolIdAndClassNameIgnoreCaseAndSchoolYear(
                            schoolId, importedClass.getClassName(), importedClass.getSchoolYear())
                    .orElseGet(() -> {
                        StudentTrackingClass created = new StudentTrackingClass();
                        created.setClassName(importedClass.getClassName());
                        created.setSchoolYear(importedClass.getSchoolYear());
                        created.setSchool(school);
                        return classRepository.save(created);
                    });
            List<TrackedStudent> currentStudents = studentRepository
                    .findByTrackingClassIdOrderByDisplayOrderAscIdAsc(trackingClass.getId());
            int nextOrder = currentStudents.stream().map(TrackedStudent::getDisplayOrder)
                    .filter(value -> value != null).max(Integer::compareTo).orElse(0) + 1;

            Map<String, TrackedStudent> studentsByName = currentStudents.stream()
                    .collect(Collectors.toMap(student -> nameKey(student.getFullName()), student -> student,
                            (first, duplicate) -> first, LinkedHashMap::new));
            List<TrackedStudent> newStudents = new ArrayList<>();
            for (StudentTrackingExcelParser.ImportedStudent importedStudent : importedClass.getStudents()) {
                String key = nameKey(importedStudent.getFullName());
                if (!studentsByName.containsKey(key)) {
                    TrackedStudent student = newStudent(trackingClass, importedStudent.getFullName(), nextOrder++);
                    studentsByName.put(key, student);
                    newStudents.add(student);
                }
            }
            if (!newStudents.isEmpty()) {
                studentRepository.saveAll(newStudents);
            }

            List<Integer> importedStudentIds = importedClass.getStudents().stream()
                    .map(importedStudent -> studentsByName.get(nameKey(importedStudent.getFullName())).getId())
                    .distinct()
                    .collect(Collectors.toList());
            // The workbook is the class's homeroom book; subject teachers' books are left untouched.
            Map<Integer, StudentMonthlyRecord> records = new LinkedHashMap<>();
            if (!importedStudentIds.isEmpty()) {
                records.putAll(bookRecordsByStudent(importedStudentIds, semester, month, null, null));
            }
            for (StudentTrackingExcelParser.ImportedStudent importedStudent : importedClass.getStudents()) {
                TrackedStudent student = studentsByName.get(nameKey(importedStudent.getFullName()));
                StudentMonthlyRecord record = records.computeIfAbsent(student.getId(), ignored -> {
                    StudentMonthlyRecord created = new StudentMonthlyRecord();
                    created.setStudent(student);
                    created.setSemester(semester);
                    created.setMonth(month);
                    return created;
                });
                record.setStudent(student);
                record.setSemester(semester);
                record.setMonth(month);
                copyImportedToRecord(importedStudent, record);
                importedStudentCount++;
            }
            monthlyRecordRepository.saveAll(records.values());
        }
        return new ImportSummary(importedClasses.size(), importedStudentCount);
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Vui long chon file Excel");
        }
        if (file.getSize() > MAX_IMPORT_BYTES) {
            throw new IllegalArgumentException("File Excel toi da 5 MB");
        }
        String originalName = file.getOriginalFilename();
        String lowerName = originalName == null ? "" : originalName.toLowerCase(Locale.ROOT);
        if (!lowerName.endsWith(".xlsx") && !lowerName.endsWith(".xls")) {
            throw new IllegalArgumentException("Chi chap nhan file .xls hoac .xlsx");
        }
    }

    private TrackedStudent newStudent(StudentTrackingClass trackingClass, String fullName, int displayOrder) {
        TrackedStudent student = new TrackedStudent();
        student.setTrackingClass(trackingClass);
        student.setFullName(fullName);
        student.setDisplayOrder(displayOrder);
        return student;
    }

    private void validateRow(TrackingRowForm row) {
        if (row == null || row.getStudentId() == null) {
            throw new IllegalArgumentException("Dong hoc sinh khong hop le");
        }
        cleanRequired(row.getFullName(), 150, "Ho va ten");
        validateScore(row.getRegularScore1());
        validateScore(row.getRegularScore2());
        validateScore(row.getMidtermScore());
        validateScore(row.getFinalScore());
        validateScore(row.getAverageScore());
        if (row.getProgressComment() != null && row.getProgressComment().length() > 2000) {
            throw new IllegalArgumentException("Nhan xet toi da 2000 ky tu");
        }
        row.setResultEvaluation(cleanEvaluation(row.getResultEvaluation()));
        row.setAttendanceDates(cleanAttendanceNote(row.getAttendanceDates()));
    }

    private void validateScore(BigDecimal score) {
        if (score != null && (score.compareTo(BigDecimal.ZERO) < 0 || score.compareTo(BigDecimal.TEN) > 0)) {
            throw new IllegalArgumentException("Diem phai tu 0 den 10");
        }
    }

    private void validateSemester(int semester) {
        if (semester != 1 && semester != 2) {
            throw new IllegalArgumentException("Hoc ky chi co the la 1 hoac 2");
        }
    }

    public List<TrackedStudent> findStudentsOfClass(Integer classId) {
        return studentRepository.findByTrackingClassIdOrderByDisplayOrderAscIdAsc(classId);
    }

    public List<Integer> monthsForSemester(int semester) {
        validateSemester(semester);
        return semester == 1 ? List.of(9, 10, 11, 12, 1) : List.of(2, 3, 4, 5);
    }

    public String currentSchoolYear() {
        return calculateSchoolYear(LocalDate.now());
    }

    public String calculateSchoolYear(LocalDate date) {
        if (date == null) {
            date = LocalDate.now();
        }
        int year = date.getYear();
        int month = date.getMonthValue();
        if (month >= 8) {
            return year + "-" + (year + 1);
        } else {
            return (year - 1) + "-" + year;
        }
    }

    public int defaultMonth(int semester) {
        validateSemester(semester);
        int currentMonth = LocalDate.now().getMonthValue();
        if (semester == 1 && (currentMonth >= 9 || currentMonth == 1)) {
            return currentMonth;
        }
        if (semester == 2 && currentMonth >= 2 && currentMonth <= 5) {
            return currentMonth;
        }
        return semester == 1 ? 9 : 2;
    }

    private void validateMonth(int semester, int month) {
        if (!monthsForSemester(semester).contains(month)) {
            throw new IllegalArgumentException("Thang khong thuoc hoc ky da chon");
        }
    }

    private String cleanRequired(String value, int maxLength, String fieldName) {
        String cleaned = value == null ? "" : value.trim().replaceAll("\\s+", " ");
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException(fieldName + " khong duoc de trong");
        }
        if (cleaned.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " qua dai");
        }
        return cleaned;
    }

    private String nameKey(String fullName) {
        return cleanRequired(fullName, 150, "Ho va ten").toLowerCase(Locale.ROOT);
    }

    private String normalizeForSearch(String value) {
        if (value == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(value.trim(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }

    private void copyRecordToRow(StudentSemesterRecord record, TrackingRowForm row) {
        row.setRegularScore1(record.getRegularScore1());
        row.setRegularScore2(record.getRegularScore2());
        row.setMidtermScore(record.getMidtermScore());
        row.setFinalScore(record.getFinalScore());
        row.setAverageScore(record.getAverageScore());
        row.setProgressComment(record.getProgressComment());
        row.setResultEvaluation(record.getResultEvaluation());
        row.setAttendanceStatus(record.getAttendanceStatus());
        row.setAttendanceDates(record.getAttendanceDates());
    }

    private void copyRecordToRow(StudentMonthlyRecord record, TrackingRowForm row) {
        row.setRegularScore1(record.getRegularScore1());
        row.setRegularScore2(record.getRegularScore2());
        row.setMidtermScore(record.getMidtermScore());
        row.setFinalScore(record.getFinalScore());
        row.setAverageScore(record.getAverageScore());
        row.setProgressComment(record.getProgressComment());
        row.setResultEvaluation(record.getResultEvaluation());
        row.setAttendanceStatus(record.getAttendanceStatus());
        row.setAttendanceDates(record.getAttendanceDates());
    }

    private void copyRowToRecord(TrackingRowForm row, StudentMonthlyRecord record, boolean includeAttendance) {
        record.setRegularScore1(row.getRegularScore1());
        record.setRegularScore2(row.getRegularScore2());
        record.setMidtermScore(row.getMidtermScore());
        record.setFinalScore(row.getFinalScore());
        record.setAverageScore(row.getAverageScore());
        record.setProgressComment(row.getProgressComment() == null ? null : row.getProgressComment().trim());
        record.setResultEvaluation(cleanEvaluation(row.getResultEvaluation()));
        if (includeAttendance) {
            record.setAttendanceStatus(row.getAttendanceStatus());
            record.setAttendanceDates(cleanAttendanceNote(row.getAttendanceDates()));
        }
    }

    private void copyImportedToRecord(StudentTrackingExcelParser.ImportedStudent imported,
                                      StudentMonthlyRecord record) {
        record.setRegularScore1(imported.getRegularScore1());
        record.setRegularScore2(imported.getRegularScore2());
        record.setMidtermScore(imported.getMidtermScore());
        record.setFinalScore(imported.getFinalScore());
        record.setAverageScore(imported.getAverageScore());
        record.setProgressComment(imported.getProgressComment());
        record.setResultEvaluation(cleanEvaluation(imported.getResultEvaluation()));
        record.setAttendanceStatus(imported.getAttendanceStatus());
        record.setAttendanceDates(cleanAttendanceNote(imported.getAttendanceDates()));
    }

    public static final Set<String> VALID_EVALUATIONS = Set.of("Tốt", "Khá", "Đạt", "Chưa đạt");

    private String cleanEvaluation(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        for (String valid : VALID_EVALUATIONS) {
            if (valid.equalsIgnoreCase(trimmed)) {
                return valid;
            }
        }
        if (trimmed.length() > 50) {
            throw new IllegalArgumentException("Danh gia ket qua toi da 50 ky tu");
        }
        return trimmed;
    }

    private String cleanAttendanceNote(String value) {
        String raw = value == null ? "" : value.replace("\r\n", "\n").replace('\r', '\n').trim();
        if (raw.isEmpty()) {
            return null;
        }
        if (raw.length() > 500) {
            throw new IllegalArgumentException("So ngay toi da 500 ky tu");
        }
        return raw;
    }

    public static class ImportSummary {
        private final int classCount;
        private final int studentCount;

        public ImportSummary(int classCount, int studentCount) {
            this.classCount = classCount;
            this.studentCount = studentCount;
        }

        public int getClassCount() { return classCount; }
        public int getStudentCount() { return studentCount; }
    }

    @Transactional
    public void recordExamScore(Integer classId, String studentFullName, String scoreType, BigDecimal score) {
        recordExamScore(classId, studentFullName, scoreType, score, null, null, null, null);
    }

    @Transactional
    public void recordExamScore(Integer classId, String studentFullName, String scoreType, BigDecimal score,
                                Integer gradeMonth, String teacherId, Integer subjectId, Integer examId) {
        if (classId == null || studentFullName == null || scoreType == null || score == null) return;
        TrackedStudent student = studentRepository
                .findFirstByTrackingClassIdAndFullNameIgnoreCase(classId, studentFullName.trim())
                .orElse(null);
        if (student == null) return;

        java.time.LocalDate now = java.time.LocalDate.now();
        int currentMonth = gradeMonth != null && gradeMonth >= 1 && gradeMonth <= 12
                ? gradeMonth : now.getMonthValue();
        int semester = (currentMonth >= 9 || currentMonth == 1) ? 1 : 2;

        // Khi tạo đề theo Khối (hoặc BGH/Admin tạo đề chung), ưu tiên ánh xạ theo đúng giáo viên được phân công dạy môn đó ở lớp của học sinh.
        String effectiveTeacherId = teacherId;
        if (subjectId != null && assignmentRepository != null) {
            var assignmentOpt = assignmentRepository.findByTrackingClassIdAndSubjectId(classId, subjectId);
            if (assignmentOpt.isPresent() && assignmentOpt.get().getTeacher() != null) {
                effectiveTeacherId = assignmentOpt.get().getTeacher().getId();
            }
        }

        storeExamScore(student, scoreType, score, semester, currentMonth, effectiveTeacherId, subjectId, examId);
    }

    @Transactional
    public EssayScoreSync recordEssayScore(Result result) {
        var exam = result.getExam();
        if (exam == null || exam.isPractice() || exam.getScoreType() == null || exam.getScoreType().isBlank()) {
            return new EssayScoreSync(null, null, "");
        }
        String scoreType = exam.getScoreType().strip().toUpperCase(Locale.ROOT);
        if ("MID_TERM_1".equals(scoreType) || "MID_TERM_2".equals(scoreType)) {
            scoreType = "MIDTERM";
        }
        if (!Set.of("REGULAR_1", "REGULAR_2", "MIDTERM", "FINAL").contains(scoreType)) {
            return new EssayScoreSync(null, null, "Loại điểm của đề thi chưa có cột tương ứng trong sổ theo dõi.");
        }
        var pupil = result.getUsers();
        if (pupil == null || pupil.getTrackingClass() == null || pupil.getFullName() == null || pupil.getFullName().isBlank()) {
            return new EssayScoreSync(null, null, "Tài khoản học sinh chưa được gắn với lớp trong sổ theo dõi.");
        }
        Integer classId = pupil.getTrackingClass().getId();
        String name = pupil.getFullName().strip().replaceAll("\\s+", " ");
        TrackedStudent student = studentRepository.findForExamScore(classId, name).orElse(null);
        if (student == null) {
            return new EssayScoreSync(null, null, "Học sinh chưa có tên trong sổ theo dõi của lớp.");
        }
        Integer subjectId = exam.getResolvedSubjectId();
        String teacherId = subjectId == null || assignmentRepository == null ? null
                : assignmentRepository.findByTrackingClassIdAndSubjectId(classId, subjectId)
                .map(assignment -> assignment.getTeacher()).map(teacher -> teacher.getId()).orElse(null);
        if (teacherId == null) {
            return new EssayScoreSync(null, null, "Môn của đề thi chưa có giáo viên được phân công trong lớp của học sinh.");
        }
        Integer month = essayScoreMonth(result, student.getId(), teacherId, subjectId);
        if (month == null) {
            return new EssayScoreSync(null, null, "Chưa xác định được tháng trong năm học. Hãy chọn tháng ghi điểm của đề thi.");
        }
        int semester = (month >= 9 || month == 1) ? 1 : 2;
        storeExamScore(student, scoreType, BigDecimal.valueOf(result.getMark()), semester, month, teacherId, subjectId, exam.getId());
        result.setScoreMonth(month);
        return new EssayScoreSync(month, semester, "");
    }

    private Integer essayScoreMonth(Result result, Integer studentId, String teacherId, Integer subjectId) {
        Integer configured = result.getExam().getGradeMonth();
        if (isGradebookMonth(configured)) return configured;
        if (isGradebookMonth(result.getScoreMonth())) return result.getScoreMonth();
        Integer previous = monthlyRecordRepository.findFirstByExamIdAndStudentIdAndTeacherIdAndSubjectIdOrderByIdDesc(
                result.getExam().getId(), studentId, teacherId, subjectId)
                .map(StudentMonthlyRecord::getMonth).orElse(null);
        if (isGradebookMonth(previous)) return previous;
        Timestamp submitted = result.getEndTime() == null ? result.getStartTime() : result.getEndTime();
        Integer submissionMonth = submitted == null ? null : submitted.toLocalDateTime().getMonthValue();
        return isGradebookMonth(submissionMonth) ? submissionMonth : null;
    }

    private boolean isGradebookMonth(Integer month) {
        return month != null && (monthsForSemester(1).contains(month) || monthsForSemester(2).contains(month));
    }

    private void storeExamScore(TrackedStudent student, String scoreType, BigDecimal score, int semester, int month,
                                String teacherId, Integer subjectId, Integer examId) {
        List<StudentMonthlyRecord> records = monthlyRecordRepository
                .findByStudentIdInAndSemesterAndMonthAndTeacherIdAndSubjectId(
                        List.of(student.getId()), semester, month, teacherId, subjectId);
        StudentMonthlyRecord record = records.isEmpty() ? null : records.get(0);
        if (record == null) {
            record = new StudentMonthlyRecord();
            record.setStudent(student);
            record.setSemester(semester);
            record.setMonth(month);
        }
        record.setTeacherId(teacherId);
        record.setSubjectId(subjectId);
        record.setExamId(examId);

        setScoreToRecord(record, scoreType, score);
        recalculateAverage(record);
        monthlyRecordRepository.save(record);
    }

    public record EssayScoreSync(Integer month, Integer semester, String warning) { }

    @Transactional
    public void syncExamScoresAfterEdit(com.tttn.webthitracnghiem.model.Exam exam,
                                        String oldScoreType, Integer oldGradeMonth,
                                        String newScoreType, Integer newGradeMonth) {
        if (exam == null || exam.getId() <= 0) return;
        int examId = exam.getId();

        // 1. Cap nhat scoreMonth trong bang Result neu co
        if (resultRepository != null) {
            try {
                List<com.tttn.webthitracnghiem.model.Result> results = resultRepository.findByExamIdOrderByMarkDescEndTimeAsc(examId);
                if (results != null && !results.isEmpty()) {
                    for (com.tttn.webthitracnghiem.model.Result r : results) {
                        r.setScoreMonth(newGradeMonth);
                    }
                    resultRepository.saveAll(results);
                }
            } catch (Exception ignored) {}
        }

        // 2. Tim tat ca ban ghi so theo doi da gan voi examId nay
        List<StudentMonthlyRecord> oldRecords = monthlyRecordRepository.findByExamId(examId);

        boolean removeScoreTracking = (newScoreType == null || newScoreType.trim().isEmpty() || newGradeMonth == null || newGradeMonth < 1 || newGradeMonth > 12);
        int targetMonth = (newGradeMonth != null && newGradeMonth >= 1 && newGradeMonth <= 12) ? newGradeMonth : 1;
        int targetSemester = (targetMonth >= 9 || targetMonth == 1) ? 1 : 2;
        String teacherId = exam.getUsers() != null ? exam.getUsers().getId() : null;
        Integer subjectId = resolveSubjectId(exam);

        // Map de luu lai diem da co cua tung hoc sinh can chuyen sang thang moi: studentId -> score
        Map<Integer, BigDecimal> studentScoresToMove = new HashMap<>();

        for (StudentMonthlyRecord rec : oldRecords) {
            BigDecimal score = extractScoreFromRecord(rec, oldScoreType);
            if (removeScoreTracking) {
                clearScoreFromRecord(rec, oldScoreType);
                rec.setExamId(null);
                recalculateAverage(rec);
                monthlyRecordRepository.save(rec);
            } else if (targetMonth == rec.getMonth() && targetSemester == rec.getSemester()) {
                // Cung thang: Doi cot diem truc tiep tren ban ghi nay
                clearScoreFromRecord(rec, oldScoreType);
                setScoreToRecord(rec, newScoreType, score);
                rec.setExamId(examId);
                recalculateAverage(rec);
                monthlyRecordRepository.save(rec);
            } else {
                // Khac thang: Luu diem de chuyen sang thang moi, va xoa o thang cu
                if (score != null && rec.getStudent() != null) {
                    studentScoresToMove.put(rec.getStudent().getId(), score);
                }
                clearScoreFromRecord(rec, oldScoreType);
                rec.setExamId(null);
                recalculateAverage(rec);
                monthlyRecordRepository.save(rec);
            }
        }

        if (removeScoreTracking) {
            return;
        }

        // Neu co hoc sinh trong bang Result chua co ban ghi thi them vao studentScoresToMove
        if (resultRepository != null && userRepository != null) {
            try {
                List<com.tttn.webthitracnghiem.model.Result> results = resultRepository.findByExamIdOrderByMarkDescEndTimeAsc(examId);
                if (results != null) {
                    for (com.tttn.webthitracnghiem.model.Result r : results) {
                        if (r.getUsers() != null) {
                            com.tttn.webthitracnghiem.model.User u = userRepository.findById(r.getUsers().getId()).orElse(null);
                            if (u != null && u.getTrackingClass() != null) {
                                TrackedStudent ts = studentRepository
                                        .findFirstByTrackingClassIdAndFullNameIgnoreCase(u.getTrackingClass().getId(), u.getFullName().trim())
                                        .orElse(null);
                                if (ts != null && oldRecords.stream().noneMatch(o -> o.getStudent() != null && o.getStudent().getId().equals(ts.getId()))) {
                                    studentScoresToMove.put(ts.getId(), BigDecimal.valueOf(Math.round(r.getMark() * 100.0) / 100.0));
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        // Ghi diem cua hoc sinh can chuyen thang vao thang moi
        for (Map.Entry<Integer, BigDecimal> entry : studentScoresToMove.entrySet()) {
            Integer studentId = entry.getKey();
            BigDecimal score = entry.getValue();

            List<StudentMonthlyRecord> targetRecords = (teacherId != null && subjectId != null)
                    ? monthlyRecordRepository.findByStudentIdInAndSemesterAndMonthAndTeacherIdAndSubjectId(
                            List.of(studentId), targetSemester, targetMonth, teacherId, subjectId)
                    : java.util.Collections.emptyList();
            StudentMonthlyRecord targetRecord = targetRecords.isEmpty() ? null : targetRecords.get(0);
            if (targetRecord == null) {
                targetRecord = new StudentMonthlyRecord();
                TrackedStudent student = studentRepository.findById(studentId).orElse(null);
                if (student == null) continue;
                targetRecord.setStudent(student);
                targetRecord.setSemester(targetSemester);
                targetRecord.setMonth(targetMonth);
                targetRecord.setTeacherId(teacherId);
                targetRecord.setSubjectId(subjectId);
            }
            targetRecord.setExamId(examId);
            setScoreToRecord(targetRecord, newScoreType, score);
            recalculateAverage(targetRecord);
            monthlyRecordRepository.save(targetRecord);
        }
    }

    private BigDecimal extractScoreFromRecord(StudentMonthlyRecord rec, String scoreType) {
        if (rec == null) return null;
        if (scoreType != null) {
            switch (scoreType.toUpperCase()) {
                case "REGULAR_1": if (rec.getRegularScore1() != null) return rec.getRegularScore1(); break;
                case "REGULAR_2": if (rec.getRegularScore2() != null) return rec.getRegularScore2(); break;
                case "MIDTERM": if (rec.getMidtermScore() != null) return rec.getMidtermScore(); break;
                case "FINAL": if (rec.getFinalScore() != null) return rec.getFinalScore(); break;
            }
        }
        if (rec.getRegularScore1() != null) return rec.getRegularScore1();
        if (rec.getRegularScore2() != null) return rec.getRegularScore2();
        if (rec.getMidtermScore() != null) return rec.getMidtermScore();
        if (rec.getFinalScore() != null) return rec.getFinalScore();
        return null;
    }

    private void clearScoreFromRecord(StudentMonthlyRecord rec, String scoreType) {
        if (rec == null) return;
        if (scoreType != null) {
            switch (scoreType.toUpperCase()) {
                case "REGULAR_1": rec.setRegularScore1(null); return;
                case "REGULAR_2": rec.setRegularScore2(null); return;
                case "MIDTERM": rec.setMidtermScore(null); return;
                case "FINAL": rec.setFinalScore(null); return;
            }
        }
        rec.setRegularScore1(null);
    }

    private void setScoreToRecord(StudentMonthlyRecord rec, String scoreType, BigDecimal score) {
        if (rec == null || scoreType == null) return;
        switch (scoreType.toUpperCase()) {
            case "REGULAR_1": rec.setRegularScore1(score); break;
            case "REGULAR_2": rec.setRegularScore2(score); break;
            case "MIDTERM": rec.setMidtermScore(score); break;
            case "FINAL": rec.setFinalScore(score); break;
        }
    }

    private void recalculateAverage(StudentMonthlyRecord record) {
        if (record == null) return;
        BigDecimal reg1 = record.getRegularScore1();
        BigDecimal reg2 = record.getRegularScore2();
        BigDecimal mid = record.getMidtermScore();
        BigDecimal fin = record.getFinalScore();
        double totalWeighted = 0;
        double totalCoeff = 0;
        if (reg1 != null) { totalWeighted += reg1.doubleValue(); totalCoeff += 1; }
        if (reg2 != null) { totalWeighted += reg2.doubleValue(); totalCoeff += 1; }
        if (mid != null) { totalWeighted += mid.doubleValue() * 2; totalCoeff += 2; }
        if (fin != null) { totalWeighted += fin.doubleValue() * 3; totalCoeff += 3; }
        if (totalCoeff > 0) {
            double avg = Math.round((totalWeighted / totalCoeff) * 100.0) / 100.0;
            record.setAverageScore(BigDecimal.valueOf(avg));
        } else {
            record.setAverageScore(null);
        }
    }

    private Integer resolveSubjectId(com.tttn.webthitracnghiem.model.Exam exam) {
        if (exam == null) return null;
        if (exam.getSubject() != null) return exam.getSubject().getId();
        if (exam.getLesson() != null && exam.getLesson().getChapter() != null
                && exam.getLesson().getChapter().getSubjectClasses() != null
                && exam.getLesson().getChapter().getSubjectClasses().getSubject() != null) {
            return exam.getLesson().getChapter().getSubjectClasses().getSubject().getId();
        }
        if (exam.getLessonPlanLesson() != null && exam.getLessonPlanLesson().getChapter() != null
                && exam.getLessonPlanLesson().getChapter().getLessonPlan() != null
                && exam.getLessonPlanLesson().getChapter().getLessonPlan().getSubject() != null) {
            return exam.getLessonPlanLesson().getChapter().getLessonPlan().getSubject().getId();
        }
        return null;
    }
}
