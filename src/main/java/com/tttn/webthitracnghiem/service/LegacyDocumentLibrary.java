package com.tttn.webthitracnghiem.service;

import com.tttn.webthitracnghiem.model.Document;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.DocumentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.EntityManager;
import javax.persistence.criteria.Path;
import javax.persistence.criteria.Predicate;
import java.util.Objects;
import java.util.List;

import static com.tttn.webthitracnghiem.service.DocumentSharingPolicy.*;

@Service
@Transactional(readOnly = true)
public class LegacyDocumentLibrary {
    private final DocumentRepository documents;
    private final EntityManager entityManager;

    public LegacyDocumentLibrary(DocumentRepository documents, EntityManager entityManager) {
        this.documents = documents;
        this.entityManager = entityManager;
    }

    public Page<Document> visible(User user, Integer subject, Pageable page) {
        return documents.findAll((doc, query, cb) -> cb.and(active(doc, cb), scope(doc, cb, user),
                subject == null ? cb.conjunction() : cb.equal(doc.get("subject").get("id"), subject)), page);
    }

    public List<SharedDocumentService.SubjectFilter> subjects(User user) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(SharedDocumentService.SubjectFilter.class);
        var doc = query.from(Document.class);
        var subject = doc.join("subject");
        query.select(cb.construct(SharedDocumentService.SubjectFilter.class, subject.get("id"), subject.get("name")))
                .distinct(true).where(active(doc, cb), scope(doc, cb, user));
        return entityManager.createQuery(query).getResultList();
    }

    public Page<Document> byAuthor(User teacher, String tab, Pageable page) {
        requireTeacher(teacher);
        if ("nhap".equals(tab)) return Page.empty(page);
        return documents.findAll((doc, query, cb) -> cb.and(
                cb.equal(doc.get("users").get("id"), teacher.getId()),
                cb.or(cb.isNull(doc.get("school")), cb.equal(doc.get("school").get("id"), schoolId(teacher.getSchool()))),
                switch (tab) {
                    case "da-dang" -> active(doc, cb);
                    case "da-an" -> cb.equal(doc.get("status"), 0);
                    default -> cb.conjunction();
                }), page);
    }

    public Document read(User user, int id) {
        return documents.findOne((doc, query, cb) -> cb.and(cb.equal(doc.get("id"), id),
                active(doc, cb), scope(doc, cb, user))).orElseThrow(SharedDocumentService::missing);
    }

    public Document owned(User teacher, int id) {
        requireTeacher(teacher);
        return documents.findById(id)
                .filter(doc -> doc.getUsers() != null && teacher.getId().equals(doc.getUsers().getId()))
                .filter(doc -> doc.getSchool() == null || Objects.equals(schoolId(doc.getSchool()), schoolId(teacher.getSchool())))
                .orElseThrow(SharedDocumentService::missing);
    }

    @Transactional
    public void changeVisibility(User teacher, int id, boolean visible) {
        owned(teacher, id).setStatus(visible ? 1 : 0);
    }

    private Predicate active(Path<Document> doc, CriteriaBuilder cb) {
        return cb.or(cb.isNull(doc.get("status")), cb.equal(doc.get("status"), 1));
    }

    private Predicate scope(Path<Document> doc, CriteriaBuilder cb, User user) {
        Predicate common = cb.or(cb.isTrue(doc.get("isPublic")), cb.isNull(doc.get("school")));
        if (hasRole(user, "ROLE_ADMIN")) return cb.conjunction();
        if (user == null) return common;
        var track = user.getTrackingClass();
        Integer school = track != null && track.getSchool() != null ? schoolId(track.getSchool()) : schoolId(user.getSchool());
        if (school == null) return common;
        Predicate sameSchool = cb.equal(doc.get("school").get("id"), school);
        if (hasRole(user, "ROLE_USER")) {
            Integer grade = track == null ? null : track.getGrade();
            Predicate matchingGrade = cb.isNull(doc.get("grade"));
            if (grade != null) matchingGrade = cb.or(matchingGrade, cb.equal(doc.get("grade"), grade));
            sameSchool = cb.and(sameSchool, matchingGrade);
        }
        return cb.or(common, sameSchool);
    }
}
