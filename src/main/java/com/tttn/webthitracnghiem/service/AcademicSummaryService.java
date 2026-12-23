package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.StudentMonthlyRecord;
import com.tttn.webthitracnghiem.model.TrackedStudent;
import com.tttn.webthitracnghiem.repository.StudentMonthlyRecordRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AcademicSummaryService {

    public static final String GRADE_TOT = "Tốt";
    public static final String GRADE_KHA = "Khá";
    public static final String GRADE_DAT = "Đạt";
    public static final String GRADE_CHUA_DAT = "Chưa đạt";
    public static final String GRADE_CHUA_DU_DIEM = "Chưa đủ điểm";

    private static final Set<Integer> HK1_MONTHS = Set.of(9, 10, 11, 12, 1);
    private static final Set<Integer> HK2_MONTHS = Set.of(2, 3, 4, 5);

    private final StudentMonthlyRecordRepository monthlyRecordRepository;

    public AcademicSummaryService(StudentMonthlyRecordRepository monthlyRecordRepository) {
        this.monthlyRecordRepository = monthlyRecordRepository;
    }

    public static class SemesterSummary {
        private final BigDecimal avgRegular;
        private final BigDecimal avgMidterm;
        private final BigDecimal avgFinal;
        private final BigDecimal average;
        private final String classification;
        private final int regularCount;
        private final int midtermCount;
        private final int finalCount;
        private final String detailNote;

        public SemesterSummary(BigDecimal avgRegular, BigDecimal avgMidterm, BigDecimal avgFinal,
                               BigDecimal average, String classification,
                               int regularCount, int midtermCount, int finalCount, String detailNote) {
            this.avgRegular = avgRegular;
            this.avgMidterm = avgMidterm;
            this.avgFinal = avgFinal;
            this.average = average;
            this.classification = classification;
            this.regularCount = regularCount;
            this.midtermCount = midtermCount;
            this.finalCount = finalCount;
            this.detailNote = detailNote;
        }

        public BigDecimal getAvgRegular() { return avgRegular; }
        public BigDecimal getAvgMidterm() { return avgMidterm; }
        public BigDecimal getAvgFinal() { return avgFinal; }
        public BigDecimal getAverage() { return average; }
        public String getClassification() { return classification; }
        public int getRegularCount() { return regularCount; }
        public int getMidtermCount() { return midtermCount; }
        public int getFinalCount() { return finalCount; }
        public String getDetailNote() { return detailNote; }
        public boolean isComplete() { return average != null; }
    }

    public static class StudentSummaryRow {
        private final Integer studentId;
        private final String fullName;
        private final SemesterSummary hk1;
        private final SemesterSummary hk2;
        private final BigDecimal yearAverage;
        private final String yearClassification;

        public StudentSummaryRow(Integer studentId, String fullName,
                                 SemesterSummary hk1, SemesterSummary hk2,
                                 BigDecimal yearAverage, String yearClassification) {
            this.studentId = studentId;
            this.fullName = fullName;
            this.hk1 = hk1;
            this.hk2 = hk2;
            this.yearAverage = yearAverage;
            this.yearClassification = yearClassification;
        }

        public Integer getStudentId() { return studentId; }
        public String getFullName() { return fullName; }
        public SemesterSummary getHk1() { return hk1; }
        public SemesterSummary getHk2() { return hk2; }
        public BigDecimal getYearAverage() { return yearAverage; }
        public String getYearClassification() { return yearClassification; }
    }

    public List<StudentSummaryRow> buildSummary(List<TrackedStudent> students, Integer subjectId, String teacherId) {
        if (students == null || students.isEmpty() || subjectId == null) {
            return List.of();
        }
        List<Integer> studentIds = students.stream()
                .map(TrackedStudent::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        if (studentIds.isEmpty()) {
            return List.of();
        }

        List<StudentMonthlyRecord> records = (teacherId != null && !teacherId.isBlank())
                ? monthlyRecordRepository.findByStudentIdInAndSubjectIdAndTeacherId(studentIds, subjectId, teacherId)
                : monthlyRecordRepository.findByStudentIdInAndSubjectId(studentIds, subjectId);

        Map<Integer, List<StudentMonthlyRecord>> byStudent = records.stream()
                .filter(r -> r.getStudent() != null && r.getStudent().getId() != null)
                .collect(Collectors.groupingBy(r -> r.getStudent().getId()));

        List<StudentSummaryRow> rows = new ArrayList<>();
        for (TrackedStudent student : students) {
            List<StudentMonthlyRecord> stRecords = byStudent.getOrDefault(student.getId(), List.of());
            List<StudentMonthlyRecord> hk1Recs = stRecords.stream()
                    .filter(r -> Integer.valueOf(1).equals(r.getSemester())
                            || (r.getMonth() != null && HK1_MONTHS.contains(r.getMonth())))
                    .sorted(Comparator.comparingInt(r -> monthSortKey(r.getMonth())))
                    .collect(Collectors.toList());
            List<StudentMonthlyRecord> hk2Recs = stRecords.stream()
                    .filter(r -> Integer.valueOf(2).equals(r.getSemester())
                            || (r.getMonth() != null && HK2_MONTHS.contains(r.getMonth())))
                    .sorted(Comparator.comparingInt(r -> monthSortKey(r.getMonth())))
                    .collect(Collectors.toList());

            SemesterSummary hk1 = computeSemester(hk1Recs);
            SemesterSummary hk2 = computeSemester(hk2Recs);

            BigDecimal yearAvg = null;
            String yearClass = GRADE_CHUA_DU_DIEM;
            if (hk1.getAverage() != null && hk2.getAverage() != null) {
                yearAvg = hk1.getAverage()
                        .add(hk2.getAverage().multiply(BigDecimal.valueOf(2)))
                        .divide(BigDecimal.valueOf(3), 1, RoundingMode.HALF_UP);
                yearClass = classify(yearAvg);
            }

            rows.add(new StudentSummaryRow(student.getId(), student.getFullName(), hk1, hk2, yearAvg, yearClass));
        }
        return rows;
    }

    public SemesterSummary computeSemester(List<StudentMonthlyRecord> recs) {
        List<BigDecimal> regulars = new ArrayList<>();
        List<BigDecimal> midterms = new ArrayList<>();
        List<BigDecimal> finals = new ArrayList<>();
        List<String> notes = new ArrayList<>();

        for (StudentMonthlyRecord r : recs) {
            List<String> parts = new ArrayList<>();
            if (r.getRegularScore1() != null) {
                regulars.add(r.getRegularScore1());
                parts.add("TX1:" + stripTrailing(r.getRegularScore1()));
            }
            if (r.getRegularScore2() != null) {
                regulars.add(r.getRegularScore2());
                parts.add("TX2:" + stripTrailing(r.getRegularScore2()));
            }
            if (r.getMidtermScore() != null) {
                midterms.add(r.getMidtermScore());
                parts.add("GK:" + stripTrailing(r.getMidtermScore()));
            }
            if (r.getFinalScore() != null) {
                finals.add(r.getFinalScore());
                parts.add("CK:" + stripTrailing(r.getFinalScore()));
            }
            if (!parts.isEmpty() && r.getMonth() != null) {
                notes.add("T" + r.getMonth() + "(" + String.join(", ", parts) + ")");
            }
        }

        BigDecimal avgRegExact = meanExact(regulars);
        BigDecimal avgMidExact = meanExact(midterms);
        BigDecimal avgFinExact = meanExact(finals);

        BigDecimal avgRegDisplay = round1(avgRegExact);
        BigDecimal avgMidDisplay = round1(avgMidExact);
        BigDecimal avgFinDisplay = round1(avgFinExact);

        BigDecimal semAvg = null;
        String classification = GRADE_CHUA_DU_DIEM;
        if (avgRegExact != null && avgMidExact != null && avgFinExact != null) {
            // Công thức: (TB_DTX + TB_GK * 2 + TB_CK * 3) / 6
            BigDecimal weighted = avgRegExact
                    .add(avgMidExact.multiply(BigDecimal.valueOf(2)))
                    .add(avgFinExact.multiply(BigDecimal.valueOf(3)));
            semAvg = weighted.divide(BigDecimal.valueOf(6), 1, RoundingMode.HALF_UP);
            classification = classify(semAvg);
        }

        return new SemesterSummary(
                avgRegDisplay, avgMidDisplay, avgFinDisplay,
                semAvg, classification,
                regulars.size(), midterms.size(), finals.size(),
                String.join(" · ", notes)
        );
    }

    public static String classify(BigDecimal score) {
        if (score == null) return GRADE_CHUA_DU_DIEM;
        if (score.compareTo(BigDecimal.valueOf(9.0)) >= 0) return GRADE_TOT;
        if (score.compareTo(BigDecimal.valueOf(7.0)) >= 0) return GRADE_KHA;
        if (score.compareTo(BigDecimal.valueOf(5.0)) >= 0) return GRADE_DAT;
        return GRADE_CHUA_DAT;
    }

    public Map<String, Long> countStats(List<StudentSummaryRow> rows, String tab) {
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put(GRADE_TOT, 0L);
        stats.put(GRADE_KHA, 0L);
        stats.put(GRADE_DAT, 0L);
        stats.put(GRADE_CHUA_DAT, 0L);
        stats.put(GRADE_CHUA_DU_DIEM, 0L);
        if (rows == null) return stats;
        for (StudentSummaryRow row : rows) {
            String cls = getClassificationForTab(row, tab);
            stats.put(cls, stats.getOrDefault(cls, 0L) + 1L);
        }
        return stats;
    }

    private String getClassificationForTab(StudentSummaryRow row, String tab) {
        if ("hk1".equalsIgnoreCase(tab)) return row.getHk1().getClassification();
        if ("hk2".equalsIgnoreCase(tab)) return row.getHk2().getClassification();
        return row.getYearClassification();
    }

    private BigDecimal meanExact(List<BigDecimal> values) {
        if (values == null || values.isEmpty()) return null;
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal v : values) {
            sum = sum.add(v);
        }
        return sum.divide(BigDecimal.valueOf(values.size()), 6, RoundingMode.HALF_UP);
    }

    private BigDecimal round1(BigDecimal value) {
        return value == null ? null : value.setScale(1, RoundingMode.HALF_UP);
    }

    private String stripTrailing(BigDecimal val) {
        return val == null ? "" : val.stripTrailingZeros().toPlainString();
    }

    private int monthSortKey(Integer month) {
        if (month == null) return 99;
        return month >= 9 ? month : month + 12;
    }

    public byte[] exportExcel(String className, String subjectName, String tab, List<StudentSummaryRow> rows) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String tabLabel = "hk1".equalsIgnoreCase(tab) ? "Học kỳ 1"
                    : ("hk2".equalsIgnoreCase(tab) ? "Học kỳ 2" : "Tổng kết cả năm");
            Sheet sheet = wb.createSheet("Xep loai hoc luc");

            Font titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            CellStyle titleStyle = wb.createCellStyle();
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);

            Font headerFont = wb.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            CellStyle cellStyle = wb.createCellStyle();
            cellStyle.setBorderBottom(BorderStyle.THIN);
            cellStyle.setBorderTop(BorderStyle.THIN);
            cellStyle.setBorderLeft(BorderStyle.THIN);
            cellStyle.setBorderRight(BorderStyle.THIN);
            cellStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle centerStyle = wb.createCellStyle();
            centerStyle.cloneStyleFrom(cellStyle);
            centerStyle.setAlignment(HorizontalAlignment.CENTER);

            boolean isYear = "year".equalsIgnoreCase(tab);
            int totalCols = isYear ? 8 : 7;

            Row r0 = sheet.createRow(0);
            Cell c0 = r0.createCell(0);
            c0.setCellValue("BẢNG TỔNG HỢP ĐIỂM & XẾP LOẠI HỌC LỰC - " + tabLabel.toUpperCase(Locale.ROOT));
            c0.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, totalCols - 1));

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Môn học: " + (subjectName != null ? subjectName : "") + "   |   Lớp: " + (className != null ? className : ""));
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, totalCols - 1));

            Row header = sheet.createRow(3);
            header.setHeightInPoints(24);
            String[] cols = isYear
                    ? new String[]{"STT", "Họ và tên", "ĐTB HK1 (×1)", "Xếp loại HK1", "ĐTB HK2 (×2)", "Xếp loại HK2", "ĐTB Cả năm", "Xếp loại Cả năm"}
                    : new String[]{"STT", "Họ và tên", "TB ĐTX (×1)", "TB ĐGK (×2)", "TB ĐCK (×3)", "ĐTB " + tabLabel, "Xếp loại Học lực"};
            for (int i = 0; i < cols.length; i++) {
                Cell hc = header.createCell(i);
                hc.setCellValue(cols[i]);
                hc.setCellStyle(headerStyle);
            }

            int rowIdx = 4;
            for (int i = 0; i < rows.size(); i++) {
                StudentSummaryRow r = rows.get(i);
                Row er = sheet.createRow(rowIdx++);
                createCell(er, 0, String.valueOf(i + 1), centerStyle);
                createCell(er, 1, r.getFullName(), cellStyle);
                if (isYear) {
                    createCell(er, 2, fmt(r.getHk1().getAverage()), centerStyle);
                    createCell(er, 3, r.getHk1().getClassification(), centerStyle);
                    createCell(er, 4, fmt(r.getHk2().getAverage()), centerStyle);
                    createCell(er, 5, r.getHk2().getClassification(), centerStyle);
                    createCell(er, 6, fmt(r.getYearAverage()), centerStyle);
                    createCell(er, 7, r.getYearClassification(), centerStyle);
                } else {
                    SemesterSummary s = "hk2".equalsIgnoreCase(tab) ? r.getHk2() : r.getHk1();
                    createCell(er, 2, fmt(s.getAvgRegular()), centerStyle);
                    createCell(er, 3, fmt(s.getAvgMidterm()), centerStyle);
                    createCell(er, 4, fmt(s.getAvgFinal()), centerStyle);
                    createCell(er, 5, fmt(s.getAverage()), centerStyle);
                    createCell(er, 6, s.getClassification(), centerStyle);
                }
            }

            for (int i = 0; i < totalCols; i++) {
                sheet.autoSizeColumn(i);
                if (sheet.getColumnWidth(i) < 3500) {
                    sheet.setColumnWidth(i, 3800);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private void createCell(Row row, int col, String value, CellStyle style) {
        Cell cell = row.createCell(col);
        cell.setCellValue(value != null ? value : "");
        cell.setCellStyle(style);
    }

    private String fmt(BigDecimal val) {
        return val == null ? "-" : val.toPlainString();
    }
}
