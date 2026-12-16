package com.vendora.catalog.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.catalog.dto.DtoCategoryRequest;
import com.vendora.catalog.dto.DtoCategory;
import com.vendora.catalog.ICategoryService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
