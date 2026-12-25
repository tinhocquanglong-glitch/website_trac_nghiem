package com.tttn.webthitracnghiem.repository;

import com.tttn.webthitracnghiem.model.SharedDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface SharedDocumentRepository extends JpaRepository<SharedDocument, Integer>, JpaSpecificationExecutor<SharedDocument> {
    @Query("select d.id from SharedDocument d where d.state in :states or d.pendingFileKey is not null order by d.id")
    List<Integer> findIdsRequiringConversion(@Param("states") Collection<SharedDocument.State> states);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from SharedDocument d where d.id = :id")
    Optional<SharedDocument> lockById(@Param("id") Integer id);
}
