package com.vendora.controllers;

import com.vendora.dto.request.DtoCategoryRequest;
import com.vendora.dto.response.DtoCategory;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;

public interface IRestCategoryController {

    RootEntity<DtoCategory> createCategory(DtoCategoryRequest input);

    RootEntity<DtoCategory> findCategoryById(Long id);

    RootEntity<RestPageableEntity<DtoCategory>> findAllCategories(RestPageableRequest request);

    RootEntity<DtoCategory> updateCategoryById(Long id, DtoCategoryRequest input);

    RootEntity<Void> deleteCategoryById(Long id);
}
