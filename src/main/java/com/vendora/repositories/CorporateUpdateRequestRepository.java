package com.vendora.repositories;

import com.vendora.entities.CorporateUpdateRequest;
import com.vendora.enums.CorporateUpdateRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CorporateUpdateRequestRepository extends JpaRepository<CorporateUpdateRequest, Long> {

    Optional<CorporateUpdateRequest> findTopByUserIdOrderByCreatedAtDesc(Long userId);

    Page<CorporateUpdateRequest> findAllByStatus(CorporateUpdateRequestStatus status, Pageable pageable);

    boolean existsByUserIdAndStatus(Long userId, CorporateUpdateRequestStatus status);

    Optional<CorporateUpdateRequest> findByUserEmail(String email);
}
