package com.tttn.webthitracnghiem.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SharedDocumentConversionMonitor {
    private static final Logger LOG = LoggerFactory.getLogger(SharedDocumentConversionMonitor.class);
    private final SharedDocumentService documents;

    public SharedDocumentConversionMonitor(SharedDocumentService documents) {
        this.documents = documents;
    }

    @Scheduled(fixedDelayString = "${app.shared-documents.poll-ms:4000}")
    public void collectResults() {
        for (Integer id : documents.pending()) {
            try {
                documents.process(id);
            } catch (RuntimeException failure) {
                LOG.error("Could not update conversion for shared document {}", id, failure);
            }
        }
        try {
            documents.purgeRetiredFiles();
        } catch (RuntimeException failure) {
            LOG.error("Could not purge retired document attachments", failure);
        }
    }
}
