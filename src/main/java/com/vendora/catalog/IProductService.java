package com.vendora.catalog;

import com.vendora.catalog.domain.Product;
import com.vendora.catalog.dto.DtoProductRequest;
import com.vendora.catalog.dto.DtoBulkImportResponse;
import com.vendora.catalog.dto.DtoProduct;
import com.vendora.catalog.dto.DtoProductImage;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface IProductService {

    DtoProduct createProduct(DtoProductRequest input, Long authenticatedUserId);

    DtoBulkImportResponse bulkImportProducts(MultipartFile csvFile, Long storeId, Long userId);

    DtoProduct findProductById(Long id);

    RestPageableEntity<DtoProduct> findAllProducts(RestPageableRequest request, String search, Long categoryId);

    DtoProduct updateProductById(Long id, DtoProductRequest input, Long authenticatedUserId);

    void deleteProductById(Long id, Long authenticatedUserId);

    RestPageableEntity<DtoProduct> findAllByStoreId(Long storeId, RestPageableRequest request);

    long countByStoreIdAndStockAtMost(Long storeId, int maxStock);

    /** The product, or PRODUCT_NOT_FOUND. */
    Product getProduct(Long id);

    void reduceStock(Long productId, int quantity);

    void increaseStock(Long productId, int quantity);

    List<DtoProductImage> uploadImages(Long productId, List<MultipartFile> files, Long authenticatedUserId);

    void deleteImage(Long productId, Long imageId, Long authenticatedUserId);

    DtoProduct setPrimaryImage(Long productId, Long imageId, Long authenticatedUserId);
}
