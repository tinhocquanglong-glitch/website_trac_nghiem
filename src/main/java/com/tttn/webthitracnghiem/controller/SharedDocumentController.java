package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.SharedDocument;
import com.tttn.webthitracnghiem.model.SharedDocument.Audience;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.UserRepository;
import com.tttn.webthitracnghiem.service.DocxTextEditor;
import com.tttn.webthitracnghiem.service.DocumentSharingPolicy;
import com.tttn.webthitracnghiem.service.LegacyDocumentLibrary;
import com.tttn.webthitracnghiem.service.SharedDocumentService;
import com.tttn.webthitracnghiem.service.SharedDocumentStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

@Controller
@RequestMapping("/tai-lieu/chia-se")
public class SharedDocumentController {
    private static final Logger LOG = LoggerFactory.getLogger(SharedDocumentController.class);
    private static final String MANAGE = "redirect:/tai-lieu/chia-se/cua-toi";
    private final UserRepository users;
    private final SharedDocumentService documents;
    private final DocumentSharingPolicy policy;
    private final SharedDocumentStorage storage;
    private final LegacyDocumentLibrary legacy;

    public SharedDocumentController(UserRepository users, SharedDocumentService documents,
                                    DocumentSharingPolicy policy, SharedDocumentStorage storage, LegacyDocumentLibrary legacy) {
        this.users = users;
        this.documents = documents;
        this.policy = policy;
        this.storage = storage;
        this.legacy = legacy;
    }

    @GetMapping
    public String library(Principal principal, @RequestParam(required = false) Integer subject,
                          @RequestParam(required = false) Audience audience, @RequestParam(defaultValue = "0") int page,
                          Model model) {
        User user = user(principal);
        if (DocumentSharingPolicy.hasRole(user, "ROLE_TEACHER")) return MANAGE;
        var catalog = documents.visible(user, subject, audience, page(page, "publishedAt"));
        var articles = audience == null ? legacy.visible(user, subject, page(page, "createDate")) : org.springframework.data.domain.Page.empty();
        model.addAttribute("documents", catalog);
        model.addAttribute("articles", articles);
        model.addAttribute("totalPages", Math.max(catalog.getTotalPages(), articles.getTotalPages()));
        model.addAttribute("classLabels", documents.classLabels(catalog.getContent()));
        var subjects = Stream.concat(documents.subjectFilters(user).stream(), legacy.subjects(user).stream())
                .distinct().sorted(Comparator.comparing(SharedDocumentService.SubjectFilter::name,
                        Comparator.nullsLast(Comparator.naturalOrder()))).toList();
        model.addAttribute("subjects", subjects);
        model.addAttribute("subject", subject);
        model.addAttribute("audience", audience);
        return "shared-document/library";
    }

    @GetMapping("/cua-toi")
    public String manage(Principal principal, @RequestParam(defaultValue = "0") int page,
                         @RequestParam(defaultValue = "tat-ca") String tab, Model model) {
        User teacher = user(principal);
        String selected = Set.of("nhap", "da-dang", "da-an").contains(tab) ? tab : "tat-ca";
        var catalog = documents.byAuthor(teacher, selected, page(page, "createdAt"));
        var articles = legacy.byAuthor(teacher, selected, page(page, "createDate"));
        model.addAttribute("documents", catalog);
        model.addAttribute("articles", articles);
        model.addAttribute("tab", selected);
        model.addAttribute("totalPages", Math.max(catalog.getTotalPages(), articles.getTotalPages()));
        model.addAttribute("classLabels", documents.classLabels(catalog.getContent()));
        return "shared-document/manage";
    }

    @GetMapping("/thong-bao")
    public String notices(Principal principal, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("notices", documents.notices(user(principal), page(page, "createdAt")));
        return "shared-document/notices";
    }

    @GetMapping("/dang")
    public String create(Principal principal, Model model) {
        return editor(user(principal), null, model);
    }

    @GetMapping("/{id}/chinh-sua")
    public String editForm(Principal principal, @PathVariable Integer id, Model model) {
        User teacher = user(principal);
        SharedDocument doc = documents.authorDocument(teacher, id);
        if (doc.getState() == SharedDocument.State.HIDDEN && doc.getPublishedAt() == null) return MANAGE + "?tab=da-an";
        return editor(teacher, doc, model);
    }

    @PostMapping(value = "/ban-nhap", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> draft(Principal principal, @RequestParam(required = false) Integer id,
            @RequestParam(required = false) String title, @RequestParam(required = false) String content,
            @RequestParam(required = false) Integer subjectId, @RequestParam(required = false) Audience audience,
            @RequestParam(required = false) String schoolYear, @RequestParam(required = false) Integer grade,
            @RequestParam(required = false) Set<Integer> classIds, @RequestParam(required = false) MultipartFile file,
            @RequestPart(required = false) DocxTextEditor.ChangeSet wordChanges) {
        try {
            var fields = new SharedDocumentService.DraftFields(title, content, subjectId, audience, schoolYear, grade,
                    classIds == null ? Set.of() : classIds);
            SharedDocument doc = documents.saveDraft(user(principal), id, fields, file, wordChanges);
            return ResponseEntity.ok(draftStatus(doc));
        } catch (IllegalArgumentException problem) {
            return problem(HttpStatus.BAD_REQUEST, problem.getMessage());
        } catch (AccessDeniedException problem) {
            return problem(HttpStatus.FORBIDDEN, problem.getMessage());
        } catch (IOException problem) {
            LOG.error("Could not save document draft", problem);
            return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Chưa lưu được tài liệu. Hãy thử lại.");
        }
    }

    @GetMapping("/{id}/trang-thai")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> status(Principal principal, @PathVariable Integer id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(draftStatus(documents.authorDocument(user(principal), id)));
    }

    @GetMapping("/{id}/word")
    @ResponseBody
    public ResponseEntity<?> word(Principal principal, @PathVariable Integer id) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(documents.wordEditor(user(principal), id));
        } catch (IllegalArgumentException problem) {
            return problem(HttpStatus.BAD_REQUEST, problem.getMessage());
        } catch (IOException problem) {
            LOG.warn("Could not open shared document {} as Word", id, problem);
            return problem(HttpStatus.BAD_REQUEST, "Chưa mở được tệp Word để chỉnh sửa. Bạn có thể chọn tệp thay thế.");
        }
    }

    @GetMapping("/{id}/xem-truoc")
    public ResponseEntity<Resource> authorPreview(Principal principal, @PathVariable Integer id) {
        return deliver(documents.authorDocument(user(principal), id), true);
    }

    @PostMapping("/{id}/cong-bo")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> publish(Principal principal, @PathVariable Integer id) {
        try {
            documents.publishDraft(user(principal), id);
            return ResponseEntity.ok(Map.of("id", id));
        } catch (IllegalArgumentException e) {
            return problem(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (AccessDeniedException e) {
            return problem(HttpStatus.FORBIDDEN, e.getMessage());
        }
    }

    @PostMapping(value = "/dang", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> upload(Principal principal, @RequestParam String title,
                                                     @RequestParam(required = false) String description,
                                                     @RequestParam Integer subjectId, @RequestParam Audience audience,
                                                     @RequestParam(required = false) String schoolYear,
                                                     @RequestParam(required = false) Integer grade,
                                                     @RequestParam(required = false) Set<Integer> classIds,
                                                     @RequestParam MultipartFile file) {
        try {
            SharedDocument doc = documents.submit(user(principal), title, description, subjectId, audience,
                    schoolYear, grade, classIds == null ? Set.of() : classIds, file);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", doc.getId()));
        } catch (IllegalArgumentException problem) {
            return ResponseEntity.badRequest().body(Map.of("message", problem.getMessage()));
        } catch (AccessDeniedException problem) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", problem.getMessage()));
        } catch (IOException problem) {
            LOG.error("Could not store a shared document", problem);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "Chưa lưu được tài liệu. Hãy thử lại."));
        }
    }

    @GetMapping("/{id}")
    public String detail(Principal principal, @PathVariable Integer id, Model model) {
        SharedDocument doc = documents.read(user(principal), id);
        model.addAttribute("document", doc);
        model.addAttribute("classLabels", documents.classLabels(List.of(doc)));
        return "shared-document/detail";
    }

    @GetMapping("/{id}/xem")
    public ResponseEntity<Resource> preview(Principal principal, @PathVariable Integer id) {
        return deliver(documents.read(user(principal), id), true);
    }

    @GetMapping("/{id}/tai")
    public ResponseEntity<Resource> download(Principal principal, @PathVariable Integer id) {
        return deliver(documents.read(user(principal), id), false);
    }

    @PostMapping("/{id}/sua")
    public String edit(Principal principal, @PathVariable Integer id, @RequestParam String title,
                       @RequestParam(required = false) String description, RedirectAttributes redirect) {
        try {
            documents.edit(user(principal), id, title, description);
        } catch (IllegalArgumentException problem) {
            redirect.addFlashAttribute("error", problem.getMessage());
        }
        return MANAGE;
    }

    @PostMapping("/{id}/an")
    public String hide(Principal principal, @PathVariable Integer id, RedirectAttributes redirect) {
        documents.hide(user(principal), id);
        redirect.addFlashAttribute("hiddenDocument", id);
        return MANAGE + "?tab=da-an";
    }

    @PostMapping("/{id}/khoi-phuc")
    public String restore(Principal principal, @PathVariable Integer id, RedirectAttributes redirect) {
        try {
            documents.restore(user(principal), id);
            redirect.addFlashAttribute("message", "Đã khôi phục tài liệu.");
            return MANAGE;
        } catch (AccessDeniedException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return MANAGE + "?tab=da-an";
        }
    }

    @GetMapping("/{id}/xac-nhan-xoa")
    public String confirmDelete(Principal principal, @PathVariable Integer id, Model model) {
        model.addAttribute("document", documents.authorDocument(user(principal), id));
        return "shared-document/confirm-delete";
    }

    @PostMapping("/{id}/xoa")
    public String delete(Principal principal, @PathVariable Integer id,
                         @RequestParam(defaultValue = "false") boolean confirmed, RedirectAttributes redirect) {
        if (!confirmed) return "redirect:/tai-lieu/chia-se/" + id + "/xac-nhan-xoa";
        documents.delete(user(principal), id);
        redirect.addFlashAttribute("message", "Đã xóa vĩnh viễn tài liệu.");
        return MANAGE;
    }

    @PostMapping("/bai-viet/{id}/trang-thai")
    public String legacyVisibility(Principal principal, @PathVariable int id, @RequestParam boolean visible,
                                   RedirectAttributes redirect) {
        legacy.changeVisibility(user(principal), id, visible);
        if (visible) redirect.addFlashAttribute("message", "Đã khôi phục bài viết.");
        else redirect.addFlashAttribute("hiddenArticle", id);
        return visible ? MANAGE : MANAGE + "?tab=da-an";
    }

    @PostMapping("/{id}/thu-lai")
    public String retry(Principal principal, @PathVariable Integer id, RedirectAttributes redirect) {
        try {
            documents.retry(user(principal), id);
        } catch (AccessDeniedException problem) {
            redirect.addFlashAttribute("error", problem.getMessage());
        }
        return MANAGE;
    }

    private User user(Principal principal) {
        if (principal == null) throw SharedDocumentService.missing();
        return users.findById(principal.getName()).orElseThrow(SharedDocumentService::missing);
    }

    private String editor(User teacher, SharedDocument doc, Model model) {
        model.addAttribute("options", policy.options(teacher));
        model.addAttribute("draft", doc);
        model.addAttribute("classLabels", doc == null ? Map.of() : documents.classLabels(List.of(doc)));
        model.addAttribute("published", doc != null && doc.getPublishedAt() != null);
        model.addAttribute("maxMegabytes", storage.maxMegabytes());
        return "shared-document/create";
    }

    private Map<String, Object> draftStatus(SharedDocument doc) {
        return Map.of("id", doc.getId(), "state", doc.getState().name(), "fileName", doc.getFileName(),
                "fileVersion", doc.hasFile() ? doc.getFileKey() : "", "canEditWord", "docx".equals(doc.getExtension()),
                "updatingAttachment", doc.getPendingFileKey() != null,
                "attachmentFailure", doc.getAttachmentFailure() == null ? "" : doc.getAttachmentFailure(),
                "processing", doc.isProcessing(), "failure", doc.getFailure() == null ? "" : doc.getFailure(),
                "previewReady", doc.hasFile() && !doc.isProcessing() && storage.resource(doc, true).isReadable());
    }

    private ResponseEntity<Map<String, Object>> problem(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }

    private PageRequest page(int page, String sort) {
        return PageRequest.of(Math.max(0, page), 18, Sort.by(Sort.Direction.DESC, sort, "id"));
    }

    private ResponseEntity<Resource> deliver(SharedDocument doc, boolean preview) {
        if (!doc.hasFile() || doc.isProcessing()) throw SharedDocumentService.missing();
        Resource resource = storage.resource(doc, preview);
        if (!resource.isReadable()) throw SharedDocumentService.missing();
        ContentDisposition.Builder disposition = preview ? ContentDisposition.inline() : ContentDisposition.attachment();
        if (preview) disposition.filename("tai-lieu.pdf");
        else disposition.filename(doc.getFileName(), StandardCharsets.UTF_8);
        MediaType type = preview ? MediaType.APPLICATION_PDF : MediaType.parseMediaType(storage.mediaType(doc.getExtension()));
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.build().toString())
                .header("X-Content-Type-Options", "nosniff").body(resource);
    }
}
