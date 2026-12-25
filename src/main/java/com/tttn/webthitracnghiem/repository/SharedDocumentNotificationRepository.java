package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.SharedDocumentNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SharedDocumentNotificationRepository extends JpaRepository<SharedDocumentNotification, Integer>,
        JpaSpecificationExecutor<SharedDocumentNotification> {
    @Query("select distinct u.id from User u join u.roles r where r.roleName = 'ROLE_USER' " +
            "and (u.status is null or u.status = 1) and u.trackingClass.id in :classIds")
    List<String> findStudentIds(@Param("classIds") Collection<Integer> classIds);

    @Modifying
    @Query("delete from SharedDocumentNotification n where n.document.id = :documentId")
    void deleteForDocument(@Param("documentId") Integer documentId);

}
