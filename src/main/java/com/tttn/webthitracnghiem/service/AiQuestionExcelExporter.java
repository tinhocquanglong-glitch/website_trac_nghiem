package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.SaveAiQuestionsRequest;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

@Service
public class AiQuestionExcelExporter {

    public static final String[] HEADERS = {
            "STT", "Câu hỏi", "Đáp án A", "Đáp án B", "Đáp án C", "Đáp án D", "Đáp án đúng", "Mức độ"
    };

    public byte[] export(String subjectName, List<SaveAiQuestionsRequest.QuestionItem> questions) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Danh sách câu hỏi");
            sheet.setDisplayGridlines(true);

            // Fonts
            XSSFFont headerFont = workbook.createFont();
            headerFont.setFontName("Calibri");
            headerFont.setFontHeightInPoints((short) 11);
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            XSSFFont regularFont = workbook.createFont();
            regularFont.setFontName("Calibri");
            regularFont.setFontHeightInPoints((short) 11);

            XSSFFont boldFont = workbook.createFont();
            boldFont.setFontName("Calibri");
            boldFont.setFontHeightInPoints((short) 11);
            boldFont.setBold(true);

            // Header Style
            XSSFCellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.SEA_GREEN.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setBorder(headerStyle);

            // Body Style (Left, Wrap text)
            XSSFCellStyle leftWrapStyle = workbook.createCellStyle();
            leftWrapStyle.setFont(regularFont);
            leftWrapStyle.setAlignment(HorizontalAlignment.LEFT);
            leftWrapStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            leftWrapStyle.setWrapText(true);
            setBorder(leftWrapStyle);

            // Body Style (Center)
            XSSFCellStyle centerStyle = workbook.createCellStyle();
            centerStyle.setFont(regularFont);
            centerStyle.setAlignment(HorizontalAlignment.CENTER);
            centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setBorder(centerStyle);

            // Body Style (Center Bold for Correct Answer)
            XSSFCellStyle centerBoldStyle = workbook.createCellStyle();
            centerBoldStyle.setFont(boldFont);
            centerBoldStyle.setAlignment(HorizontalAlignment.CENTER);
            centerBoldStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setBorder(centerBoldStyle);

            // Create Header Row
            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(28);
            for (int col = 0; col < HEADERS.length; col++) {
                Cell cell = headerRow.createCell(col);
                cell.setCellValue(HEADERS[col]);
                cell.setCellStyle(headerStyle);
            }

            // Fill Data Rows
            int rowIdx = 1;
            if (questions != null) {
                for (SaveAiQuestionsRequest.QuestionItem q : questions) {
                    if (q == null) continue;
                    Row row = sheet.createRow(rowIdx);
                    row.setHeightInPoints(24);

                    // 0: STT
                    Cell cellStt = row.createCell(0);
                    cellStt.setCellValue(rowIdx);
                    cellStt.setCellStyle(centerStyle);

                    // 1: Câu hỏi
                    Cell cellTitle = row.createCell(1);
                    cellTitle.setCellValue(q.getTitle() != null ? q.getTitle().trim() : "");
                    cellTitle.setCellStyle(leftWrapStyle);

                    // 2: Đáp án A
                    Cell cellOptA = row.createCell(2);
                    cellOptA.setCellValue(q.getOptionA() != null ? q.getOptionA().trim() : "");
                    cellOptA.setCellStyle(leftWrapStyle);

                    // 3: Đáp án B
                    Cell cellOptB = row.createCell(3);
                    cellOptB.setCellValue(q.getOptionB() != null ? q.getOptionB().trim() : "");
                    cellOptB.setCellStyle(leftWrapStyle);

                    // 4: Đáp án C
                    Cell cellOptC = row.createCell(4);
                    cellOptC.setCellValue(q.getOptionC() != null ? q.getOptionC().trim() : "");
                    cellOptC.setCellStyle(leftWrapStyle);

                    // 5: Đáp án D
                    Cell cellOptD = row.createCell(5);
                    cellOptD.setCellValue(q.getOptionD() != null ? q.getOptionD().trim() : "");
                    cellOptD.setCellStyle(leftWrapStyle);

                    // 6: Đáp án đúng
                    Cell cellAns = row.createCell(6);
                    cellAns.setCellValue(getAnswerLetter(q.getAns()));
                    cellAns.setCellStyle(centerBoldStyle);

                    // 7: Mức độ
                    Cell cellLevel = row.createCell(7);
                    cellLevel.setCellValue(getLevelText(q.getLevel()));
                    cellLevel.setCellStyle(centerStyle);

                    rowIdx++;
                }
            }

            // Column Widths
            sheet.setColumnWidth(0, 8 * 256);   // STT
            sheet.setColumnWidth(1, 45 * 256);  // Câu hỏi
            sheet.setColumnWidth(2, 25 * 256);  // Đáp án A
            sheet.setColumnWidth(3, 25 * 256);  // Đáp án B
            sheet.setColumnWidth(4, 25 * 256);  // Đáp án C
            sheet.setColumnWidth(5, 25 * 256);  // Đáp án D
            sheet.setColumnWidth(6, 15 * 256);  // Đáp án đúng
            sheet.setColumnWidth(7, 16 * 256);  // Mức độ

            // Freeze header row
            sheet.createFreezePane(0, 1);

            // Enable auto-filter for all headers if there is data
            if (rowIdx > 1) {
                sheet.setAutoFilter(new CellRangeAddress(0, rowIdx - 1, 0, HEADERS.length - 1));
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private void setBorder(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    public static String getAnswerLetter(int ans) {
        switch (ans) {
            case 1: return "A";
            case 2: return "B";
            case 3: return "C";
            case 4: return "D";
            default: return "A";
        }
    }

    public static String getLevelText(int level) {
        switch (level) {
            case 1: return "Nhận biết";
            case 2: return "Thông hiểu";
            case 3: return "Vận dụng";
            default: return "Nhận biết";
        }
    }
}
