package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.SharedDocument;
import com.tttn.webthitracnghiem.model.SharedDocument.Audience;
import com.tttn.webthitracnghiem.model.SharedDocument.State;
import com.tttn.webthitracnghiem.model.SharedDocumentFileCleanup;
import com.tttn.webthitracnghiem.model.SharedDocumentNotification;
import com.tttn.webthitracnghiem.model.StudentTrackingClass;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.SharedDocumentNotificationRepository;
import com.tttn.webthitracnghiem.repository.SharedDocumentFileCleanupRepository;
import com.tttn.webthitracnghiem.repository.SharedDocumentRepository;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.service.SharedDocumentStorage.ConversionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.EntityManager;
import javax.persistence.criteria.Path;
import javax.persistence.criteria.Predicate;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.tttn.webthitracnghiem.service.DocumentSharingPolicy.*;

@Service
@Transactional(readOnly = true)
public class SharedDocumentService {
    private static final Logger LOG = LoggerFactory.getLogger(SharedDocumentService.class);
    private final SharedDocumentRepository documents;
    private final SharedDocumentNotificationRepository notifications;
    private final StudentTrackingClassRepository classes;
    private final DocumentSharingPolicy policy;
    private final SharedDocumentStorage storage;
    private final SharedDocumentFileCleanupRepository cleanup;
    private final EntityManager entityManager;

    public SharedDocumentService(SharedDocumentRepository documents, SharedDocumentNotificationRepository notifications,
                                 StudentTrackingClassRepository classes, DocumentSharingPolicy policy,
                                 SharedDocumentStorage storage, SharedDocumentFileCleanupRepository cleanup,
                                 EntityManager entityManager) {
        this.documents = documents;
        this.notifications = notifications;
        this.classes = classes;
        this.policy = policy;
        this.storage = storage;
        this.cleanup = cleanup;
        this.entityManager = entityManager;
    }

    public Page<SharedDocument> visible(User student, Integer subject, Audience audience, Pageable page) {
        return documents.findAll((doc, query, cb) -> cb.and(visible(doc, cb, student),
                subject == null ? cb.conjunction() : cb.equal(doc.get("subject").get("id"), subject),
                audience == null ? cb.conjunction() : cb.equal(doc.get("audience"), audience)), page);
    }

    public List<SubjectFilter> subjectFilters(User student) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(SubjectFilter.class);
        var doc = query.from(SharedDocument.class);
        var subject = doc.join("subject");
        query.select(cb.construct(SubjectFilter.class, subject.get("id"), subject.get("name"))).distinct(true)
                .where(visible(doc, cb, student)).orderBy(cb.asc(subject.get("name")));
        return entityManager.createQuery(query).getResultList();
    }

    public Map<Integer, String> classLabels(List<SharedDocument> visible) {
        Set<Integer> ids = visible.stream().flatMap(doc -> doc.getClassIds().stream()).collect(Collectors.toSet());
        if (ids.isEmpty()) return Map.of();
        Map<Integer, String> labels = classes.findAllById(ids).stream()
                .collect(Collectors.toMap(StudentTrackingClass::getId, StudentTrackingClass::getClassName));
        return visible.stream().filter(doc -> doc.getAudience() == Audience.CLASSES)
                .collect(Collectors.toMap(SharedDocument::getId, doc -> doc.getClassIds().stream()
                        .map(labels::get).filter(Objects::nonNull).sorted().collect(Collectors.joining(", "))));
    }

    public Page<SharedDocument> byAuthor(User teacher, String tab, Pageable page) {
        requireTeacher(teacher);
        return documents.findAll((doc, query, cb) -> cb.and(
                cb.equal(doc.get("author").get("id"), teacher.getId()),
                cb.equal(doc.get("school").get("id"), schoolId(teacher.getSchool())),
                switch (tab) {
                    case "nhap" -> doc.get("state").in(State.DRAFT, State.DRAFT_PROCESSING, State.DRAFT_FAILED, State.PROCESSING, State.FAILED);
                    case "da-dang" -> cb.equal(doc.get("state"), State.PUBLISHED);
                    case "da-an" -> cb.equal(doc.get("state"), State.HIDDEN);
                    default -> cb.conjunction();
                }), page);
    }

    public SharedDocument authorDocument(User teacher, Integer id) {
        requireTeacher(teacher);
        return documents.findById(id).filter(doc -> belongsTo(doc, teacher)).orElseThrow(SharedDocumentService::missing);
    }

    public SharedDocument read(User user, Integer id) {
        Specification<SharedDocument> specification = (doc, query, cb) -> {
            Predicate allowed = visible(doc, cb, user);
            if (hasRole(user, "ROLE_TEACHER")) {
                allowed = cb.or(allowed, cb.and(cb.equal(doc.get("state"), State.PUBLISHED),
                        cb.equal(doc.get("author").get("id"), user.getId()),
                        cb.equal(doc.get("school").get("id"), schoolId(user.getSchool()))));
            }
            return cb.and(cb.equal(doc.get("id"), id), allowed);
        };
        return documents.findOne(specification).orElseThrow(SharedDocumentService::missing);
    }

    public Page<DocumentNotice> notices(User student, Pageable page) {
        if (!hasRole(student, "ROLE_USER")) return Page.empty(page);
        Specification<SharedDocumentNotification> eligible = (notice, query, cb) ->
                cb.and(cb.equal(notice.get("recipientId"), student.getId()), visible(notice.join("document"), cb, student));
        return notifications.findAll(eligible, page)
                .map(notice -> {
                    SharedDocument doc = notice.getDocument();
                    return new DocumentNotice(doc.getId(), doc.getTitle(), doc.getSubject().getName(),
                            doc.getAuthor().getFullName(), notice.getCreatedAt());
                });
    }

    @Transactional(rollbackFor = IOException.class, isolation = Isolation.READ_COMMITTED)
    public SharedDocument submit(User teacher, String title, String description, Integer subjectId, Audience audience,
                                 String year, Integer grade, Set<Integer> targetClasses, MultipartFile file) throws IOException {
        String cleanTitle = title(title);
        String cleanDescription = description(description);
        var grant = policy.authorize(teacher, subjectId, audience, year, grade, targetClasses);
        var stored = storage.store(file);
        discardOnRollback(stored);
        SharedDocument doc = documents.save(new SharedDocument(cleanTitle, cleanDescription, teacher, grant.subject(),
                audience, audience == Audience.SCHOOL ? null : year, audience == Audience.GRADE ? grade : null,
                grant.classIds(), stored.key(), stored.name(), stored.extension()));
        if (doc.isPdf()) publish(doc, teacher);
        return doc;
    }

    @Transactional(rollbackFor = IOException.class)
    public SharedDocument saveDraft(User teacher, Integer id, DraftFields fields, MultipartFile file,
                                    DocxTextEditor.ChangeSet wordChanges) throws IOException {
        requireTeacher(teacher);
        String draftTitle = clean(fields.title(), 180, "Tiêu đề");
        String content = clean(fields.content(), 20000, "Nội dung");
        SharedDocument doc = id == null ? null : owned(teacher, id);
        boolean upload = file != null && !file.isEmpty();
        if (wordChanges != null && (doc == null || upload)) {
            throw new IllegalArgumentException("Hãy chọn sửa nội dung Word hoặc thay tệp cho lần lưu này.");
        }
        if (doc != null && doc.getState() == State.HIDDEN && doc.getPublishedAt() == null) throw missing();
        if (doc != null && doc.getPublishedAt() != null) {
            doc.editContent(title(draftTitle), content);
            if (upload || wordChanges != null) {
                if (doc.getPendingFileKey() != null) throw new IllegalArgumentException("Bản cập nhật trước đang được xử lý.");
                policy.authorize(teacher, doc.getSubject().getId(), doc.getAudience(), doc.getSchoolYear(), doc.getGrade(), doc.getClassIds());
                var stored = storeAttachment(doc, file, wordChanges);
                doc.stageAttachment(stored.key(), stored.name(), stored.extension());
                if ("pdf".equals(stored.extension())) activateAttachment(doc);
            }
            ensureContent(doc);
            return doc;
        }

        Audience scope = fields.audience() == null ? Audience.SCHOOL : fields.audience();
        String year = scope == Audience.SCHOOL ? null : clean(fields.year(), 24, "Năm học");
        Integer grade = scope == Audience.GRADE ? fields.grade() : null;
        Set<Integer> targets = scope == Audience.CLASSES ? fields.classes() : Set.of();
        boolean hasTarget = !targets.isEmpty() || grade != null;
        var subject = policy.authorize(teacher, fields.subject(), hasTarget ? scope : Audience.SCHOOL,
                year, grade, targets).subject();
        if (doc == null) {
            doc = new SharedDocument(draftTitle, "", teacher, subject, scope, year, grade, targets,
                    UUID.randomUUID().toString(), "", "");
            doc.prepareDraft();
        } else {
            doc.scope(subject, scope, year, grade, targets);
            doc.holdForReview();
        }
        doc.editContent(draftTitle, content);
        if (upload || wordChanges != null) replaceAttachment(doc, storeAttachment(doc, file, wordChanges));
        return documents.save(doc);
    }

    @Transactional
    public WordEditor wordEditor(User teacher, Integer id) throws IOException {
        SharedDocument doc = owned(teacher, id);
        if (!"docx".equals(doc.getExtension())) throw missing();
        return new WordEditor(doc.getFileKey(), storage.readWord(doc));
    }

    @Transactional
    public void delete(User teacher, Integer id) {
        SharedDocument doc = owned(teacher, id);
        notifications.deleteForDocument(id);
        retireAttachment(doc);
        if (doc.getPendingFileKey() != null) {
            retireAttachment(doc.getPendingFileKey(), doc.getPendingExtension(), doc.getPendingJobKey());
        }
        documents.delete(doc);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void publishDraft(User teacher, Integer id) {
        SharedDocument doc = owned(teacher, id);
        if (doc.getState() == State.PUBLISHED) return;
        if (doc.getState() != State.DRAFT) throw new IllegalArgumentException("Bản xem chưa sẵn sàng để đăng.");
        title(doc.getTitle());
        ensureContent(doc);
        if (doc.hasFile() && !storage.resource(doc, true).isReadable()) {
            throw new IllegalArgumentException("Bản xem chưa sẵn sàng. Hãy chọn lại tệp.");
        }
        publish(doc, teacher);
    }

    @Transactional
    public void edit(User teacher, Integer id, String title, String description) {
        SharedDocument doc = owned(teacher, id);
        if (doc.getState() == State.HIDDEN) throw missing();
        doc.edit(title(title), description(description));
    }

    @Transactional
    public void hide(User teacher, Integer id) {
        SharedDocument doc = owned(teacher, id);
        if (doc.getState() == State.HIDDEN) return;
        doc.hide();
        cleanAfterCommit(doc);
    }

    @Transactional
    public void restore(User teacher, Integer id) {
        SharedDocument doc = owned(teacher, id);
        if (doc.getState() != State.HIDDEN) return;
        if (doc.getPublishedAt() != null) {
            policy.authorize(teacher, doc.getSubject().getId(), doc.getAudience(), doc.getSchoolYear(), doc.getGrade(), doc.getClassIds());
            doc.restorePublished();
        } else if (doc.hasFile() && !doc.isPdf() && !storage.resource(doc, true).isReadable()) {
            doc.retry();
        } else {
            doc.previewReady();
        }
    }

    @Transactional
    public void retry(User teacher, Integer id) {
        SharedDocument doc = owned(teacher, id);
        if (doc.getState() == State.FAILED) {
            policy.authorize(teacher, doc.getSubject().getId(), doc.getAudience(), doc.getSchoolYear(), doc.getGrade(), doc.getClassIds());
        } else if (doc.getState() != State.DRAFT_FAILED) {
            throw missing();
        }
        cleanAfterCommit(doc);
        doc.retry();
    }

    public List<Integer> pending() { return documents.findIdsRequiringConversion(Set.of(State.PROCESSING, State.DRAFT_PROCESSING)); }

    @Transactional
    public void purgeRetiredFiles() {
        for (var attachment : cleanup.findTop40ByNextAttemptAtLessThanEqualOrderByNextAttemptAt(LocalDateTime.now())) {
            try {
                storage.purgeAttachment(attachment.getFileKey(), attachment.getExtension(), attachment.getJobKey());
                cleanup.delete(attachment);
            } catch (IOException problem) {
                LOG.warn("Could not remove retired document attachment {}. Will retry.", attachment.getFileKey(), problem);
                attachment.retryLater();
            }
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void process(Integer id) {
        SharedDocument doc = documents.lockById(id).orElse(null);
        if (doc == null) return;
        if (doc.getPendingFileKey() != null) {
            processAttachment(doc);
            return;
        }
        if (!doc.isProcessing()) return;
        try {
            ConversionResult result = storage.poll(doc);
            switch (result) {
                case READY -> {
                    if (doc.getState() == State.DRAFT_PROCESSING) doc.previewReady();
                    else publish(doc, doc.getAuthor());
                }
                case FAILED -> doc.fail("Không tạo được bản xem. Hãy thử lại hoặc xuất tài liệu thành PDF rồi đăng lại.");
                case WAITING -> {
                    if (doc.getProcessingSince().isBefore(LocalDateTime.now().minusMinutes(30))) {
                        doc.fail("Hết thời gian chuẩn bị bản xem. Hãy thử lại hoặc đăng bản PDF.");
                    }
                }
            }
        } catch (AccessDeniedException failure) {
            doc.fail("Phân công giảng dạy đã thay đổi. Hãy kiểm tra quyền đăng và thử lại.");
        } catch (IOException | IllegalArgumentException failure) {
            LOG.warn("Could not prepare shared document {}", id, failure);
            doc.fail("Không đọc được tệp hoặc bản xem. Hãy thử lại hoặc đăng bản PDF.");
        }
        if (!doc.isProcessing()) cleanAfterCommit(doc);
    }

    private void processAttachment(SharedDocument doc) {
        try {
            var result = storage.poll(doc.getPendingFileKey(), doc.getPendingExtension(), doc.getPendingJobKey());
            if (result == ConversionResult.READY) {
                activateAttachment(doc);
                cleanAfterCommit(doc);
                return;
            }
            if (result == ConversionResult.WAITING && doc.getPendingSince().isAfter(LocalDateTime.now().minusMinutes(30))) return;
        } catch (IOException | IllegalArgumentException problem) {
            LOG.warn("Could not prepare replacement for document {}", doc.getId(), problem);
        }
        retireAttachment(doc.getPendingFileKey(), doc.getPendingExtension(), doc.getPendingJobKey());
        doc.failAttachment("Không tạo được bản xem cho tệp mới. Tệp hiện tại vẫn giữ nguyên. Hãy thử lại hoặc chọn tệp khác.");
    }

    private void publish(SharedDocument doc, User teacher) {
        if (!Objects.equals(schoolId(teacher.getSchool()), doc.getSchool().getId())) {
            throw new AccessDeniedException("Trường của giáo viên đã thay đổi.");
        }
        policy.authorize(teacher, doc.getSubject().getId(), doc.getAudience(), doc.getSchoolYear(), doc.getGrade(), doc.getClassIds());
        Collection<Integer> targets = switch (doc.getAudience()) {
            case SCHOOL -> List.of();
            case CLASSES -> doc.getClassIds();
            case GRADE -> classes.findBySchoolIdAndGradeOrderByClassNameAsc(doc.getSchool().getId(), doc.getGrade()).stream()
                    .filter(c -> Objects.equals(c.getSchoolYear(), doc.getSchoolYear())).map(StudentTrackingClass::getId).toList();
        };
        doc.publish();
        if (!targets.isEmpty()) {
            notifications.saveAll(notifications.findStudentIds(targets).stream()
                    .map(recipient -> new SharedDocumentNotification(recipient, doc)).toList());
        }
    }

    private SharedDocument owned(User teacher, Integer id) {
        requireTeacher(teacher);
        return documents.lockById(id).filter(doc -> belongsTo(doc, teacher))
                .orElseThrow(SharedDocumentService::missing);
    }

    private boolean belongsTo(SharedDocument doc, User teacher) {
        return teacher.getId().equals(doc.getAuthor().getId())
                && Objects.equals(schoolId(teacher.getSchool()), doc.getSchool().getId());
    }

    private Predicate visible(Path<SharedDocument> doc, CriteriaBuilder cb, User student) {
        if (!hasRole(student, "ROLE_USER")) return cb.disjunction();
        StudentTrackingClass track = student.getTrackingClass();
        Integer classSchool = track == null ? null : schoolId(track.getSchool());
        Integer school = classSchool == null ? schoolId(student.getSchool()) : classSchool;
        if (school == null) return cb.disjunction();

        Predicate audience = cb.equal(doc.get("audience"), Audience.SCHOOL);
        if (classSchool != null && active(track.getStatus())) {
            if (track.getId() != null && track.getSchoolYear() != null) {
                Predicate year = cb.equal(doc.get("schoolYear"), track.getSchoolYear());
                audience = cb.or(audience, cb.and(cb.equal(doc.get("audience"), Audience.CLASSES), year,
                        cb.isMember(track.getId(), doc.<Set<Integer>>get("classIds"))));
                if (track.getGrade() != null) {
                    audience = cb.or(audience, cb.and(cb.equal(doc.get("audience"), Audience.GRADE), year,
                            cb.equal(doc.get("grade"), track.getGrade())));
                }
            }
        }
        return cb.and(cb.equal(doc.get("state"), State.PUBLISHED), cb.equal(doc.get("school").get("id"), school), audience);
    }

    private void cleanAfterCommit(SharedDocument doc) {
        if (!doc.hasFile() || doc.isPdf()) return;
        String key = doc.getJobKey();
        String extension = doc.getExtension();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() { storage.cleanJob(key, extension); }
        });
    }

    private void discardOnRollback(SharedDocumentStorage.StoredFile stored) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) storage.discard(stored);
            }
        });
    }

    private void replaceAttachment(SharedDocument doc, SharedDocumentStorage.StoredFile stored) {
        retireAttachment(doc);
        doc.attach(stored.key(), stored.name(), stored.extension());
    }

    private SharedDocumentStorage.StoredFile storeAttachment(SharedDocument doc, MultipartFile file,
                                                            DocxTextEditor.ChangeSet wordChanges) throws IOException {
        SharedDocumentStorage.StoredFile stored;
        if (wordChanges == null) {
            stored = storage.store(file);
        } else {
            if (!"docx".equals(doc.getExtension()) || !doc.getFileKey().equals(wordChanges.version())) {
                throw new IllegalArgumentException("Tệp Word đã thay đổi. Hãy tải lại trang trước khi sửa.");
            }
            stored = storage.editWord(doc, wordChanges.edits());
        }
        discardOnRollback(stored);
        return stored;
    }

    private void activateAttachment(SharedDocument doc) {
        retireAttachment(doc);
        doc.activateAttachment();
    }

    private void retireAttachment(SharedDocument doc) {
        if (doc.hasFile()) retireAttachment(doc.getFileKey(), doc.getExtension(), doc.isPdf() ? null : doc.getJobKey());
    }

    private void retireAttachment(String key, String extension, String jobKey) {
        cleanup.save(new SharedDocumentFileCleanup(key, extension, jobKey));
    }

    private void ensureContent(SharedDocument doc) {
        if (!doc.hasFile() && (doc.getContent() == null || doc.getContent().isBlank())) {
            throw new IllegalArgumentException("Nhập nội dung hoặc đính kèm tệp tài liệu.");
        }
    }

    private String clean(String value, int maxLength, String label) {
        String clean = value == null ? "" : value.strip();
        if (clean.length() > maxLength) throw new IllegalArgumentException(label + " tối đa " + maxLength + " ký tự.");
        return clean;
    }

    private String title(String value) {
        String clean = value == null ? "" : value.strip();
        if (clean.isEmpty() || clean.length() > 180) throw new IllegalArgumentException("Nhập tiêu đề từ 1 đến 180 ký tự.");
        return clean;
    }

    private String description(String value) {
        if (value == null) return "";
        String clean = value.strip();
        if (clean.length() > 2000) throw new IllegalArgumentException("Mô tả tối đa 2000 ký tự.");
        return clean;
    }

    public static ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }

    public record SubjectFilter(Integer id, String name) { }
    public record WordEditor(String version, List<DocxTextEditor.Edit> paragraphs) { }
    public record DocumentNotice(Integer id, String title, String subject, String teacher, LocalDateTime createdAt) { }
    public record DraftFields(String title, String content, Integer subject, Audience audience, String year,
                              Integer grade, Set<Integer> classes) { }
}
