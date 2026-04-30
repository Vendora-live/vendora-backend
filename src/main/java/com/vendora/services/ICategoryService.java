package com.vendora.services;

import com.vendora.dto.request.DtoCategoryRequest;
import com.vendora.dto.response.DtoCategory;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface ICategoryService {

    DtoCategory createCategory(DtoCategoryRequest input);

    DtoCategory findCategoryById(Long id);

    RestPageableEntity<DtoCategory> findAllCategories(RestPageableRequest request);

    DtoCategory updateCategoryById(Long id, DtoCategoryRequest input);

    void deleteCategoryById(Long id);
}
