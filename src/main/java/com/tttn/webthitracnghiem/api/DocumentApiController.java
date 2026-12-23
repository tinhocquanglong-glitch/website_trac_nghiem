package com.tttn.webthitracnghiem.api;

import com.tttn.webthitracnghiem.model.Document;
import com.tttn.webthitracnghiem.model.DocumentRequest;
import com.tttn.webthitracnghiem.service.IDocumentService;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.LegacyDocumentLibrary;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/document")
public class DocumentApiController {
    @Autowired
    private IDocumentService documentService;
    @Autowired
    private LegacyDocumentLibrary legacy;
    @Autowired
    private IUserService users;

    @PostMapping
    public ResponseEntity<Document> save(@ModelAttribute DocumentRequest document, Authentication auth){
        if (auth != null && auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_TEACHER"))
                && !auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"))
                && !auth.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_SCHOOL_ADMIN"))) {
            if (document.getId() == null) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Hãy tạo tài liệu trong Thư viện tài liệu.");
            }
            Document existing = legacy.owned(users.findById(auth.getName()), document.getId());
            document.setSubject(existing.getSubject());
            document.setGrade(existing.getGrade());
        }
        return ResponseEntity.ok(documentService.save(document));
    }
}
