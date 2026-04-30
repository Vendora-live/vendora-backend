package com.vendora.controllers.impl;

import com.vendora.controllers.IRestCategoryController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoCategoryRequest;
import com.vendora.dto.response.DtoCategory;
import com.vendora.services.ICategoryService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value = "/api/categories")
@RequiredArgsConstructor
public class RestCategoryControllerImpl extends RestBaseController implements IRestCategoryController {

    private final ICategoryService categoryService;

    @PostMapping()
    @Override
    public RootEntity<DtoCategory> createCategory(@RequestBody DtoCategoryRequest input) {
        return ok(categoryService.createCategory(input));
    }

    @GetMapping("/{id}")
    @Override
    public RootEntity<DtoCategory> findCategoryById(@PathVariable Long id) {
        return ok(categoryService.findCategoryById(id));
    }

    @GetMapping()
    @Override
    public RootEntity<RestPageableEntity<DtoCategory>> findAllCategories(@ModelAttribute RestPageableRequest request) {
        return ok(categoryService.findAllCategories(request));
    }

    @PutMapping("/{id}")
    @Override
    public RootEntity<DtoCategory> updateCategoryById(@PathVariable Long id, @RequestBody DtoCategoryRequest input) {
        return ok(categoryService.updateCategoryById(id, input));
    }

    @DeleteMapping("/{id}")
    @Override
    public RootEntity<Void> deleteCategoryById(@PathVariable Long id) {
        categoryService.deleteCategoryById(id);
        return ok();
    }
}
