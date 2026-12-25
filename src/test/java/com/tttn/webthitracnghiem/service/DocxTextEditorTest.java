package com.tttn.webthitracnghiem.service;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DocxTextEditorTest {
    @Test
    void editsTheWordFileAndKeepsRunFormattingAndTables() throws IOException {
        byte[] original = fixture();
        var output = new ByteArrayOutputStream();
        try (var input = new ByteArrayInputStream(original)) {
            DocxTextEditor.write(input, output, List.of(
                    new DocxTextEditor.Edit(0, "Đề cương Toán 9"),
                    new DocxTextEditor.Edit(1, "Học kỳ II")));
        }
        try (var result = new XWPFDocument(new ByteArrayInputStream(output.toByteArray()))) {
            var paragraph = result.getParagraphs().get(0);
            assertEquals("Đề cương Toán 9", paragraph.getText());
            assertTrue(paragraph.getRuns().get(0).isBold());
            assertEquals(" Toán 9", paragraph.getRuns().get(1).getText(0));
            assertEquals("Học kỳ II", result.getTables().get(0).getRow(0).getCell(0).getText());
        }
        try (var input = new ByteArrayInputStream(original)) {
            assertEquals(List.of("Đề cương Toán 8", "Học kỳ I"),
                    DocxTextEditor.read(input).stream().map(DocxTextEditor.Edit::text).toList());
        }
    }

    @Test
    void rejectsEditsToUnknownParagraphs() throws IOException {
        try (var input = new ByteArrayInputStream(fixture())) {
            assertThrows(IllegalArgumentException.class, () -> DocxTextEditor.write(input,
                    new ByteArrayOutputStream(), List.of(new DocxTextEditor.Edit(33, "de cuong"))));
        }
    }

    private byte[] fixture() throws IOException {
        try (var document = new XWPFDocument(); var output = new ByteArrayOutputStream()) {
            var paragraph = document.createParagraph();
            var bold = paragraph.createRun();
            bold.setBold(true);
            bold.setText("Đề cương");
            paragraph.createRun().setText(" Toán 8");
            document.createTable(1, 1).getRow(0).getCell(0).setText("Học kỳ I");
            document.write(output);
            return output.toByteArray();
        }
    }
}
