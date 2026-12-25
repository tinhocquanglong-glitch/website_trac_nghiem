package com.tttn.webthitracnghiem.model;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "shared_document_file_cleanup", indexes = @Index(columnList = "next_attempt_at"))
public class SharedDocumentFileCleanup {
    @Id
    @Column(length = 36)
    private String fileKey;

    @Column(nullable = false, length = 4)
    private String extension;

    @Column(length = 64)
    private String jobKey;

    @Column(name = "next_attempt_at", nullable = false)
    private LocalDateTime nextAttemptAt;

    protected SharedDocumentFileCleanup() { }

    public SharedDocumentFileCleanup(String fileKey, String extension, String jobKey) {
        this.fileKey = fileKey;
        this.extension = extension;
        this.jobKey = jobKey;
        this.nextAttemptAt = LocalDateTime.now();
    }

    public String getFileKey() { return fileKey; }
    public String getExtension() { return extension; }
    public String getJobKey() { return jobKey; }
    public void retryLater() { nextAttemptAt = LocalDateTime.now().plusMinutes(1); }
}
