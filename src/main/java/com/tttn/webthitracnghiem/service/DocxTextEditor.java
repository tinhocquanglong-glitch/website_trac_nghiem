package com.tttn.webthitracnghiem.service;

import org.apache.poi.xwpf.usermodel.IBody;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class DocxTextEditor {
    private static final int PARAGRAPH_LIMIT = 1500;
    private static final int TEXT_LIMIT = 20000;

    private DocxTextEditor() { }

    static List<Edit> read(InputStream input) throws IOException {
        try (var document = new XWPFDocument(input)) {
            var paragraphs = paragraphs(document);
            var fields = new ArrayList<Edit>();
            for (int index = 0; index < paragraphs.size(); index++) {
                String text = paragraphs.get(index).getText();
                if (editable(paragraphs.get(index), text)) fields.add(new Edit(index, text));
            }
            return fields;
        }
    }

    static void write(InputStream input, OutputStream output, List<Edit> edits) throws IOException {
        if (edits == null || edits.isEmpty() || edits.size() > PARAGRAPH_LIMIT) throw invalidEdits();
        try (var document = new XWPFDocument(input)) {
            var paragraphs = paragraphs(document);
            var changed = new HashSet<Integer>();
            for (Edit edit : edits) {
                if (edit == null || edit.index() < 0 || edit.index() >= paragraphs.size()
                        || !changed.add(edit.index()) || !validText(edit.text())) throw invalidEdits();
                var paragraph = paragraphs.get(edit.index());
                String before = paragraph.getText();
                if (!editable(paragraph, before)) throw invalidEdits();
                if (!before.equals(edit.text())) replaceText(before, edit.text(), textParts(paragraph));
            }
            document.write(output);
        }
    }

    private static ArrayList<XWPFParagraph> paragraphs(IBody body) {
        var result = new ArrayList<XWPFParagraph>();
        collectParagraphs(body, result);
        return result;
    }

    private static void collectParagraphs(IBody body, List<XWPFParagraph> result) {
        for (var block : body.getBodyElements()) {
            if (result.size() >= PARAGRAPH_LIMIT) return;
            if (block instanceof XWPFParagraph paragraph) result.add(paragraph);
            if (block instanceof XWPFTable table) {
                for (var row : table.getRows()) {
                    for (var cell : row.getTableCells()) collectParagraphs(cell, result);
                }
            }
        }
    }

    private static boolean editable(XWPFParagraph paragraph, String text) {
        if (text.isEmpty() || !validText(text)) return false;
        var parts = textParts(paragraph);
        var plain = new StringBuilder();
        for (var part : parts) plain.append(part.text());
        return text.contentEquals(plain);
    }

    private static List<TextPart> textParts(XWPFParagraph paragraph) {
        var parts = new ArrayList<TextPart>();
        for (XWPFRun run : paragraph.getRuns()) {
            int count = run.getCTR().sizeOfTArray();
            for (int index = 0; index < count; index++) {
                var text = run.getText(index);
                if (text != null && !text.isEmpty()) parts.add(new TextPart(run, index, text));
            }
        }
        return parts;
    }

    private static void replaceText(String before, String after, List<TextPart> parts) {
        int start = 0;
        int limit = Math.min(before.length(), after.length());
        while (start < limit && before.codePointAt(start) == after.codePointAt(start)) {
            start += Character.charCount(before.codePointAt(start));
        }
        int oldEnd = before.length();
        int newEnd = after.length();
        while (oldEnd > start && newEnd > start && before.codePointBefore(oldEnd) == after.codePointBefore(newEnd)) {
            int width = Character.charCount(before.codePointBefore(oldEnd));
            oldEnd -= width;
            newEnd -= width;
        }

        // Preserve unchanged run text and apply the replacement in the first affected run's format.
        String replacement = after.substring(start, newEnd);
        int offset = 0;
        for (var part : parts) {
            int end = offset + part.text().length();
            boolean affected = start == oldEnd ? offset <= start && end >= start
                    : offset < oldEnd && end > start;
            if (affected) {
                int from = Math.max(0, start - offset);
                int to = Math.min(part.text().length(), oldEnd - offset);
                part.run().setText(part.text().substring(0, from) + replacement + part.text().substring(to), part.index());
                replacement = "";
            }
            offset = end;
        }
    }

    private static boolean validText(String text) {
        return text != null && text.length() <= TEXT_LIMIT && text.codePoints().allMatch(cp ->
                cp >= 0x20 && (cp < 0xd800 || cp > 0xdfff) && cp != 0xfffe && cp != 0xffff);
    }

    private static IllegalArgumentException invalidEdits() {
        return new IllegalArgumentException("Nội dung chỉnh sửa Word không hợp lệ. Hãy mở lại trình sửa và thử lại.");
    }

    private record TextPart(XWPFRun run, int index, String text) { }
    public record Edit(int index, String text) { }
    public record ChangeSet(String version, List<Edit> edits) { }
}
