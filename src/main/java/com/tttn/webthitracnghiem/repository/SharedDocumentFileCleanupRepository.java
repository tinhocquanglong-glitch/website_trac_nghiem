package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.SharedDocumentFileCleanup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface SharedDocumentFileCleanupRepository extends JpaRepository<SharedDocumentFileCleanup, String> {
    List<SharedDocumentFileCleanup> findTop40ByNextAttemptAtLessThanEqualOrderByNextAttemptAt(LocalDateTime now);
}
