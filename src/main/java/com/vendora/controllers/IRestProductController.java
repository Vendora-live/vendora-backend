package com.vendora.controllers;

import com.vendora.dto.request.DtoProductRequest;
import com.vendora.dto.response.DtoProduct;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestProductController {

    RootEntity<DtoProduct> createProduct(DtoProductRequest input, UserDetails userDetails);

    RootEntity<DtoProduct> findProductById(Long id);

    RootEntity<RestPageableEntity<DtoProduct>> findAllProducts(RestPageableRequest request);

    RootEntity<DtoProduct> updateProductById(Long id, DtoProductRequest input, UserDetails userDetails);

    RootEntity<Void> deleteProductById(Long id, UserDetails userDetails);

    RootEntity<RestPageableEntity<DtoProduct>> findAllByStoreId(Long storeId, RestPageableRequest request);
}
