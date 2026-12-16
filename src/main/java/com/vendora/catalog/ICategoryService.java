package com.vendora.catalog;

import com.vendora.catalog.dto.DtoCategoryRequest;
import com.vendora.catalog.dto.DtoCategory;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface ICategoryService {

    DtoCategory createCategory(DtoCategoryRequest input);

    DtoCategory findCategoryById(Long id);

    RestPageableEntity<DtoCategory> findAllCategories(RestPageableRequest request);

    DtoCategory updateCategoryById(Long id, DtoCategoryRequest input);

    void deleteCategoryById(Long id);
}
