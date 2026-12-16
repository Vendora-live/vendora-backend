package com.vendora.store.internal;

import com.vendora.store.domain.CorporateUpdateRequest;
import com.vendora.account.domain.User;
import com.vendora.store.domain.CorporateUpdateRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CorporateUpdateRequestRepository extends JpaRepository<CorporateUpdateRequest, Long> {

    Optional<CorporateUpdateRequest> findTopByUserIdOrderByCreatedAtDesc(Long userId);

    Page<CorporateUpdateRequest> findAllByStatus(CorporateUpdateRequestStatus status, Pageable pageable);

    boolean existsByUserIdAndStatus(Long userId, CorporateUpdateRequestStatus status);

    Optional<CorporateUpdateRequest> findByUserEmail(String email);

    @Modifying
    @Query("DELETE FROM CorporateUpdateRequest c WHERE c.user = :user")
    void deleteAllByUser(@Param("user") User user);
}
