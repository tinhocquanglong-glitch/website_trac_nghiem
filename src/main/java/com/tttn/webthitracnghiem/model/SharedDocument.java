package com.tttn.webthitracnghiem.model;

import org.hibernate.annotations.BatchSize;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "shared_document", indexes = {
        @Index(name = "idx_shared_document_catalog", columnList = "school_id,state,published_at"),
        @Index(name = "idx_shared_document_author", columnList = "author_id,state")
})
public class SharedDocument {
    public enum Audience { SCHOOL, CLASSES, GRADE }
    public enum State { DRAFT, DRAFT_PROCESSING, DRAFT_FAILED, PROCESSING, FAILED, PUBLISHED, HIDDEN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(columnDefinition = "text")
    private String content;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private User author;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id")
    private School school;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id")
    private Subject subject;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Audience audience;

    @ElementCollection
    @BatchSize(size = 24)
    @CollectionTable(name = "shared_document_class", joinColumns = @JoinColumn(name = "document_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"document_id", "class_id"}))
    @Column(name = "class_id", nullable = false)
    private Set<Integer> classIds = new LinkedHashSet<>();

    @Column(length = 24)
    private String schoolYear;

    private Integer grade;

    @Column(nullable = false, length = 36, unique = true)
    private String fileKey;

    @Column(nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, length = 4)
    private String extension;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private State state;

    @Column(length = 255)
    private String failure;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    private LocalDateTime processingSince;

    private int conversionAttempt;

    @Column(length = 36)
    private String pendingFileKey;

    @Column(length = 255)
    private String pendingFileName;

    @Column(length = 4)
    private String pendingExtension;

    private LocalDateTime pendingSince;

    @Column(length = 255)
    private String attachmentFailure;

    protected SharedDocument() { }

    public SharedDocument(String title, String description, User author, Subject subject, Audience audience,
                          String schoolYear, Integer grade, Set<Integer> classIds, String fileKey,
                          String fileName, String extension) {
        this.title = title;
        this.description = description;
        this.author = author;
        this.school = author.getSchool();
        this.subject = subject;
        this.audience = audience;
        this.schoolYear = schoolYear;
        this.grade = grade;
        this.classIds.addAll(classIds);
        this.fileKey = fileKey;
        this.fileName = fileName;
        this.extension = extension;
        this.state = State.PROCESSING;
        this.createdAt = LocalDateTime.now();
        this.processingSince = createdAt;
    }

    public void prepareDraft() {
        state = hasFile() && !isPdf() ? State.DRAFT_PROCESSING : State.DRAFT;
        processingSince = LocalDateTime.now();
        failure = null;
    }

    public void previewReady() {
        state = State.DRAFT;
        failure = null;
    }

    public void holdForReview() {
        if (state == State.PROCESSING) state = State.DRAFT_PROCESSING;
        if (state == State.FAILED) state = State.DRAFT_FAILED;
    }

    public void publish() {
        state = State.PUBLISHED;
        publishedAt = LocalDateTime.now();
        failure = null;
    }

    public void fail(String reason) {
        state = state == State.DRAFT_PROCESSING ? State.DRAFT_FAILED : State.FAILED;
        failure = reason;
    }

    public void retry() {
        state = state == State.FAILED ? State.PROCESSING : State.DRAFT_PROCESSING;
        failure = null;
        processingSince = LocalDateTime.now();
        conversionAttempt++;
    }

    public void hide() { state = State.HIDDEN; }

    public void restorePublished() { state = State.PUBLISHED; }

    public void edit(String title, String description) {
        this.title = title;
        this.description = description;
    }

    public void editContent(String title, String content) {
        this.title = title;
        this.content = content;
    }

    public void scope(Subject subject, Audience audience, String schoolYear, Integer grade, Set<Integer> classIds) {
        this.subject = subject;
        this.audience = audience;
        this.schoolYear = schoolYear;
        this.grade = grade;
        this.classIds.clear();
        this.classIds.addAll(classIds);
    }

    public void attach(String fileKey, String fileName, String extension) {
        this.fileKey = fileKey;
        this.fileName = fileName;
        this.extension = extension;
        conversionAttempt = 0;
        prepareDraft();
    }

    public void stageAttachment(String key, String name, String extension) {
        pendingFileKey = key;
        pendingFileName = name;
        pendingExtension = extension;
        pendingSince = LocalDateTime.now();
        attachmentFailure = null;
    }

    public void activateAttachment() {
        fileKey = pendingFileKey;
        fileName = pendingFileName;
        extension = pendingExtension;
        conversionAttempt = 0;
        clearPendingAttachment();
    }

    public void failAttachment(String reason) {
        attachmentFailure = reason;
        clearPendingAttachment();
    }

    private void clearPendingAttachment() {
        pendingFileKey = null;
        pendingFileName = null;
        pendingExtension = null;
        pendingSince = null;
    }

    public Integer getId() { return id; }
    public String getTitle() { return title; }
    public String getDisplayTitle() { return title.isBlank() ? "Tài liệu chưa đặt tên" : title; }
    public String getDescription() { return description; }
    public String getContent() { return content == null ? description : content; }
    public User getAuthor() { return author; }
    public School getSchool() { return school; }
    public Subject getSubject() { return subject; }
    public Audience getAudience() { return audience; }
    public Set<Integer> getClassIds() { return classIds; }
    public String getSchoolYear() { return schoolYear; }
    public Integer getGrade() { return grade; }
    public String getFileKey() { return fileKey; }
    public String getFileName() { return fileName; }
    public String getExtension() { return extension; }
    public State getState() { return state; }
    public String getFailure() { return failure; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public LocalDateTime getProcessingSince() { return processingSince; }
    public String getJobKey() { return fileKey + "_" + conversionAttempt; }
    public String getPendingFileKey() { return pendingFileKey; }
    public String getPendingFileName() { return pendingFileName; }
    public String getPendingExtension() { return pendingExtension; }
    public LocalDateTime getPendingSince() { return pendingSince; }
    public String getPendingJobKey() { return pendingFileKey + "_0"; }
    public String getAttachmentFailure() { return attachmentFailure; }
    public boolean hasFile() { return extension != null && !extension.isEmpty(); }
    public boolean isProcessing() { return state == State.PROCESSING || state == State.DRAFT_PROCESSING; }
    public boolean isPdf() { return "pdf".equals(extension); }

    public String getDownloadLabel() {
        return switch (extension) {
            case "pdf" -> "Tải PDF";
            case "doc", "docx" -> "Tải Word (." + extension + ")";
            case "ppt", "pptx" -> "Tải PowerPoint (." + extension + ")";
            default -> "Tải tệp gốc";
        };
    }
}
