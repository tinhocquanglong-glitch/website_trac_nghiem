package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.SharedDocument;
import com.tttn.webthitracnghiem.model.Subject;
import com.tttn.webthitracnghiem.model.User;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SharedDocumentStorageTest {
    @TempDir
    Path temp;

    @Test
    void refusesWrongFormatEvenWithAnAllowedExtensionAndLeavesNoFile() throws IOException {
        var storage = storage();
        assertThrows(IllegalArgumentException.class, () -> storage.store(upload("renamed.pdf", new byte[] {1, 2, 3})));
        try (var saved = Files.list(temp.resolve("private"))) {
            assertEquals(0, saved.count());
        }
    }

    @Test
    void rejectsEmptyOversizedAndUnsupportedFiles() {
        var storage = new SharedDocumentStorage(temp.resolve("private").toString(), temp.resolve("spool").toString(), 5, -1);
        assertThrows(IllegalArgumentException.class, () -> storage.store(upload("empty.pdf", new byte[0])));
        assertThrows(IllegalArgumentException.class, () -> storage.store(upload("huge.pdf", new byte[6])));
        assertThrows(IllegalArgumentException.class, () -> storage.store(upload("image.png", new byte[1])));
    }

    @Test
    void storesPdfUnderManagedNameAndKeepsOriginalNameForDownloads() throws IOException {
        var storage = storage();
        byte[] pdf = pdf();
        var file = storage.store(upload("C:\\Users\\Giáo viên\\Bài tập.pdf", pdf));
        SharedDocument document = document(file);
        assertEquals("Bài tập.pdf", document.getFileName());
        assertArrayEquals(pdf, Files.readAllBytes(storage.resource(document, true).getFile().toPath()));
        assertEquals(storage.resource(document, true).getFile(), storage.resource(document, false).getFile());
    }

    @Test
    void acceptsOfficePreviewFromSpoolAndRetainsOriginalWordFile() throws IOException {
        var storage = storage();
        byte[] word;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("Tài liệu chương 1");
            doc.write(output);
            word = output.toByteArray();
        }
        SharedDocument document = document(storage.store(upload("Bài tập.docx", word)));
        assertEquals(SharedDocumentStorage.ConversionResult.WAITING, storage.poll(document));
        Path job = temp.resolve("spool").resolve(document.getJobKey());
        assertArrayEquals(word, Files.readAllBytes(job.resolve("input.docx")));

        byte[] pdf = pdf();
        Files.write(job.resolve("preview.pdf"), pdf);
        assertEquals(SharedDocumentStorage.ConversionResult.READY, storage.poll(document));
        assertArrayEquals(pdf, Files.readAllBytes(storage.resource(document, true).getFile().toPath()));
        assertArrayEquals(word, Files.readAllBytes(storage.resource(document, false).getFile().toPath()));
        storage.cleanJob(document.getJobKey(), document.getExtension());
        assertFalse(Files.exists(job));
    }

    private SharedDocumentStorage storage() {
        return new SharedDocumentStorage(temp.resolve("private").toString(), temp.resolve("spool").toString(), 1024 * 1024, -1);
    }

    private SharedDocument document(SharedDocumentStorage.StoredFile file) {
        return new SharedDocument("Tài liệu", "", new User(), new Subject(), SharedDocument.Audience.SCHOOL,
                null, null, Set.of(), file.key(), file.name(), file.extension());
    }

    private MockMultipartFile upload(String name, byte[] data) { return new MockMultipartFile("file", name, null, data); }

    private byte[] pdf() throws IOException {
        try (var document = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.save(bytes);
            return bytes.toByteArray();
        }
    }
}
