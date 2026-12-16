package com.vendora.catalog.internal;

import com.vendora.catalog.domain.ProductQuestion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProductQuestionRepository extends JpaRepository<ProductQuestion, Long> {

    Page<ProductQuestion> findByProductIdOrderByCreatedAtDesc(Long productId, Pageable pageable);

    Page<ProductQuestion> findByProductStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    long countByProductStoreIdAndAnswerTextIsNull(Long storeId);

    Page<ProductQuestion> findByProductStoreIdAndAnswerTextIsNullOrderByCreatedAtDesc(Long storeId, Pageable pageable);
}
