package com.vendora.repositories;

import com.vendora.entities.ProductImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findAllByProductId(Long productId);

    Optional<ProductImage> findByIdAndProductId(Long id, Long productId);

    int countByProductId(Long productId);
}
