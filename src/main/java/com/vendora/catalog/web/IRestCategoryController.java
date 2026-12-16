package com.vendora.catalog.web;

import com.vendora.catalog.dto.DtoCategoryRequest;
import com.vendora.catalog.dto.DtoCategory;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;

public interface IRestCategoryController {

    RootEntity<DtoCategory> createCategory(DtoCategoryRequest input);

    RootEntity<DtoCategory> findCategoryById(Long id);

    RootEntity<RestPageableEntity<DtoCategory>> findAllCategories(RestPageableRequest request);

    RootEntity<DtoCategory> updateCategoryById(Long id, DtoCategoryRequest input);

    RootEntity<Void> deleteCategoryById(Long id);
}
