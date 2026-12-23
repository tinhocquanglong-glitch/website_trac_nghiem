package com.tttn.webthitracnghiem.model;

import javax.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "shared_document_notification", uniqueConstraints = @UniqueConstraint(
        name = "uk_shared_document_recipient", columnNames = {"recipient_id", "document_id"}))
public class SharedDocumentNotification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "recipient_id", nullable = false)
    private String recipientId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private SharedDocument document;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected SharedDocumentNotification() { }

    public SharedDocumentNotification(String recipientId, SharedDocument document) {
        this.recipientId = recipientId;
        this.document = document;
        this.createdAt = document.getPublishedAt();
    }

    public SharedDocument getDocument() { return document; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
