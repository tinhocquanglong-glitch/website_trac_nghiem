package com.tttn.webthitracnghiem.model;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SharedDocumentLifecycleTest {
    @Test
    void anOfficePreviewCompletesTheDraftWithoutPublishingIt() {
        var draft = draft("docx");
        assertEquals(SharedDocument.State.DRAFT_PROCESSING, draft.getState());
        draft.previewReady();
        assertEquals(SharedDocument.State.DRAFT, draft.getState());
        assertNull(draft.getPublishedAt());
    }

    @Test
    void aTextOnlyDraftDoesNotHaveAnAttachment() {
        var draft = draft("");
        assertEquals(SharedDocument.State.DRAFT, draft.getState());
        assertFalse(draft.hasFile());
    }

    @Test
    void restoringAPublishedDocumentPreservesTheOriginalPublication() {
        var doc = draft("pdf");
        doc.publish();
        var publishedAt = doc.getPublishedAt();
        doc.hide();
        doc.restorePublished();
        assertEquals(SharedDocument.State.PUBLISHED, doc.getState());
        assertEquals(publishedAt, doc.getPublishedAt());
    }

    @Test
    void aReplacementKeepsThePublishedAttachmentUntilItsPreviewIsReady() {
        var doc = draft("pdf");
        doc.publish();
        var publishedAt = doc.getPublishedAt();
        doc.stageAttachment("next-key", "update.docx", "docx");

        assertEquals("file-key", doc.getFileKey());
        assertEquals("Tải PDF", doc.getDownloadLabel());
        assertEquals(SharedDocument.State.PUBLISHED, doc.getState());

        doc.activateAttachment();

        assertEquals("next-key", doc.getFileKey());
        assertEquals("Tải Word (.docx)", doc.getDownloadLabel());
        assertEquals(SharedDocument.State.PUBLISHED, doc.getState());
        assertEquals(publishedAt, doc.getPublishedAt());
        assertNull(doc.getPendingFileKey());
    }

    @Test
    void aFailedReplacementKeepsTheCurrentOriginalAndCanBeReplacedAgain() {
        var doc = draft("docx");
        doc.publish();
        doc.stageAttachment("next-key", "update.pptx", "pptx");
        doc.failAttachment("Conversion failed");

        assertEquals("file-key", doc.getFileKey());
        assertEquals("docx", doc.getExtension());
        assertEquals("Conversion failed", doc.getAttachmentFailure());
        assertNull(doc.getPendingFileKey());

        doc.stageAttachment("another-key", "update.pdf", "pdf");
        assertNull(doc.getAttachmentFailure());
    }

    private SharedDocument draft(String extension) {
        var doc = new SharedDocument("Tài liệu", "", new User(), new Subject(), SharedDocument.Audience.SCHOOL,
                null, null, Set.of(), "file-key", extension.isEmpty() ? "" : "tai-lieu." + extension, extension);
        doc.prepareDraft();
        return doc;
    }
}
