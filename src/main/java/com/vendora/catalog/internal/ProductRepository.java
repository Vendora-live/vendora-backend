package com.vendora.catalog.internal;

import com.vendora.catalog.domain.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    Page<Product> findAllByStoreId(Long storeId, Pageable pageable);

    long countByStoreIdAndStockQuantityLessThanEqual(Long storeId, Integer max);

    boolean existsBySku(String sku);

    @Query("SELECT p FROM Product p WHERE p.id = :productId AND p.store.owner.id = :ownerId")
    Optional<Product> findByIdAndStoreOwnerId(@Param("productId") Long productId, @Param("ownerId") Long ownerId);

    // Check and decrement in one statement; 0 rows = unknown product or not enough stock.
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity - :q WHERE p.id = :id AND p.stockQuantity >= :q")
    int decreaseStock(@Param("id") Long id, @Param("q") int q);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE Product p SET p.stockQuantity = p.stockQuantity + :q WHERE p.id = :id")
    int increaseStock(@Param("id") Long id, @Param("q") int q);
}
