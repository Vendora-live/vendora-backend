package com.vendora.catalog.web;

import com.vendora.catalog.dto.DtoProductRequest;
import com.vendora.catalog.dto.DtoBulkImportResponse;
import com.vendora.catalog.dto.DtoProduct;
import com.vendora.catalog.dto.DtoProductImage;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface IRestProductController {

    RootEntity<DtoProduct> createProduct(DtoProductRequest input, UserDetails userDetails);

    RootEntity<DtoBulkImportResponse> bulkImportProducts(MultipartFile csvFile, Long storeId, UserDetails userDetails);

    ResponseEntity<byte[]> downloadCsvTemplate();

    RootEntity<DtoProduct> findProductById(Long id);

    RootEntity<RestPageableEntity<DtoProduct>> findAllProducts(RestPageableRequest request, String search, Long categoryId);

    RootEntity<DtoProduct> updateProductById(Long id, DtoProductRequest input, UserDetails userDetails);

    RootEntity<Void> deleteProductById(Long id, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoProduct>> findAllByStoreId(Long storeId, RestPageableRequest request);

    RootEntity<List<DtoProductImage>> uploadImages(Long id, List<MultipartFile> files, UserDetails userDetails);

    RootEntity<Void> deleteImage(Long id, Long imageId, UserDetails userDetails);

    RootEntity<DtoProduct> setPrimaryImage(Long id, Long imageId, UserDetails userDetails);
}
