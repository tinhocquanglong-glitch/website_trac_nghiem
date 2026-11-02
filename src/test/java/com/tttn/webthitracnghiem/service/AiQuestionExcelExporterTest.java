package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.SaveAiQuestionsRequest;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiQuestionExcelExporterTest {

    private final AiQuestionExcelExporter exporter = new AiQuestionExcelExporter();

    @Test
    @DisplayName("Xuất danh sách câu hỏi AI ra file Excel thành công với đầy đủ các cột yêu cầu")
    void shouldExportQuestionsToExcelSuccessfully() throws IOException {
        List<SaveAiQuestionsRequest.QuestionItem> questions = new ArrayList<>();

        SaveAiQuestionsRequest.QuestionItem q1 = new SaveAiQuestionsRequest.QuestionItem();
        q1.setTitle("Tập hợp số tự nhiên ký hiệu là gì?");
        q1.setOptionA("N");
        q1.setOptionB("Z");
        q1.setOptionC("Q");
        q1.setOptionD("R");
        q1.setAns(1);
        q1.setLevel(1);
        questions.add(q1);

        SaveAiQuestionsRequest.QuestionItem q2 = new SaveAiQuestionsRequest.QuestionItem();
        q2.setTitle("Số 0 có phải số nguyên tố không?");
        q2.setOptionA("Có");
        q2.setOptionB("Không");
        q2.setOptionC("Tùy trường hợp");
        q2.setOptionD("Không xác định");
        q2.setAns(2);
        q2.setLevel(2);
        questions.add(q2);

        byte[] bytes = exporter.export("Toán học", questions);
        assertThat(bytes).isNotEmpty();

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getSheetName()).isEqualTo("Danh sách câu hỏi");

            // Kiểm tra dòng Header
            Row headerRow = sheet.getRow(0);
            assertThat(headerRow.getCell(0).getStringCellValue()).isEqualTo("STT");
            assertThat(headerRow.getCell(1).getStringCellValue()).isEqualTo("Câu hỏi");
            assertThat(headerRow.getCell(2).getStringCellValue()).isEqualTo("Đáp án A");
            assertThat(headerRow.getCell(3).getStringCellValue()).isEqualTo("Đáp án B");
            assertThat(headerRow.getCell(4).getStringCellValue()).isEqualTo("Đáp án C");
            assertThat(headerRow.getCell(5).getStringCellValue()).isEqualTo("Đáp án D");
            assertThat(headerRow.getCell(6).getStringCellValue()).isEqualTo("Đáp án đúng");
            assertThat(headerRow.getCell(7).getStringCellValue()).isEqualTo("Mức độ");

            // Kiểm tra dòng Câu hỏi 1
            Row r1 = sheet.getRow(1);
            assertThat(r1.getCell(0).getNumericCellValue()).isEqualTo(1.0);
            assertThat(r1.getCell(1).getStringCellValue()).isEqualTo("Tập hợp số tự nhiên ký hiệu là gì?");
            assertThat(r1.getCell(2).getStringCellValue()).isEqualTo("N");
            assertThat(r1.getCell(3).getStringCellValue()).isEqualTo("Z");
            assertThat(r1.getCell(4).getStringCellValue()).isEqualTo("Q");
            assertThat(r1.getCell(5).getStringCellValue()).isEqualTo("R");
            assertThat(r1.getCell(6).getStringCellValue()).isEqualTo("A");
            assertThat(r1.getCell(7).getStringCellValue()).isEqualTo("Nhận biết");

            // Kiểm tra dòng Câu hỏi 2
            Row r2 = sheet.getRow(2);
            assertThat(r2.getCell(0).getNumericCellValue()).isEqualTo(2.0);
            assertThat(r2.getCell(1).getStringCellValue()).isEqualTo("Số 0 có phải số nguyên tố không?");
            assertThat(r2.getCell(2).getStringCellValue()).isEqualTo("Có");
            assertThat(r2.getCell(3).getStringCellValue()).isEqualTo("Không");
            assertThat(r2.getCell(6).getStringCellValue()).isEqualTo("B");
            assertThat(r2.getCell(7).getStringCellValue()).isEqualTo("Thông hiểu");
        }
    }
}
