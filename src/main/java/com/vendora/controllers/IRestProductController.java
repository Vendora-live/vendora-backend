package com.vendora.controllers;

import com.vendora.dto.request.DtoProductRequest;
import com.vendora.dto.response.DtoProduct;
import com.vendora.dto.response.DtoProductImage;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface IRestProductController {

    RootEntity<DtoProduct> createProduct(DtoProductRequest input, UserDetails userDetails);

    RootEntity<DtoProduct> findProductById(Long id);

    RootEntity<RestPageableEntity<DtoProduct>> findAllProducts(RestPageableRequest request);

    RootEntity<DtoProduct> updateProductById(Long id, DtoProductRequest input, UserDetails userDetails);

    RootEntity<Void> deleteProductById(Long id, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoProduct>> findAllByStoreId(Long storeId, RestPageableRequest request);

    RootEntity<List<DtoProductImage>> uploadImages(Long id, List<MultipartFile> files, UserDetails userDetails);

    RootEntity<Void> deleteImage(Long id, Long imageId, UserDetails userDetails);

    RootEntity<DtoProduct> setPrimaryImage(Long id, Long imageId, UserDetails userDetails);
}
