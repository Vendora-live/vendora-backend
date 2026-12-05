package com.vendora.services;

import com.vendora.dto.request.DtoProductRequest;
import com.vendora.dto.response.DtoBulkImportResponse;
import com.vendora.dto.response.DtoProduct;
import com.vendora.dto.response.DtoProductImage;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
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

    void reduceStock(Long productId, int quantity);

    void increaseStock(Long productId, int quantity);

    List<DtoProductImage> uploadImages(Long productId, List<MultipartFile> files, Long authenticatedUserId);

    void deleteImage(Long productId, Long imageId, Long authenticatedUserId);

    DtoProduct setPrimaryImage(Long productId, Long imageId, Long authenticatedUserId);
}
