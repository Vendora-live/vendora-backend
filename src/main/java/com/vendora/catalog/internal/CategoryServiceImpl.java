package com.vendora.catalog.internal;

import com.vendora.catalog.dto.DtoCategoryRequest;
import com.vendora.catalog.dto.DtoCategory;
import com.vendora.catalog.domain.Category;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.catalog.ICategoryService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements ICategoryService {

    private final CategoryRepository categoryRepository;
    private final CategoryMapper categoryMapper;

    @Override
    @Transactional
    public DtoCategory createCategory(DtoCategoryRequest input) {
        Category category = new Category();
        category.setName(input.getName());

        if (input.getParentId() != null) {
            Category parent = categoryRepository.findById(input.getParentId())
                    .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PARENT_NOT_FOUND, input.getParentId().toString())));
            category.setParent(parent);
        }

        return categoryMapper.toDto(categoryRepository.save(category));
    }

    @Override
    public DtoCategory findCategoryById(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CATEGORY_NOT_FOUND, id.toString())));
        return categoryMapper.toDto(category);
    }

    @Override
    public RestPageableEntity<DtoCategory> findAllCategories(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Category> categoryPage = categoryRepository.findAll(pageable);

        List<DtoCategory> dtoList = categoryPage.getContent().stream()
                .map(categoryMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(categoryPage, dtoList);
    }

    @Override
    @Transactional
    public DtoCategory updateCategoryById(Long id, DtoCategoryRequest input) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CATEGORY_NOT_FOUND, id.toString())));

        category.setName(input.getName());
        if (input.getParentId() != null) {
            Category parent = categoryRepository.findById(input.getParentId())
                    .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PARENT_NOT_FOUND, input.getParentId().toString())));
            category.setParent(parent);
        } else {
            category.setParent(null);
        }

        return categoryMapper.toDto(categoryRepository.save(category));
    }

    @Override
    @Transactional
    public void deleteCategoryById(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CATEGORY_NOT_FOUND, id.toString())));

        if (categoryRepository.existsByParentId(id)) {
            throw new BaseException(new ErrorMessage(MessageType.CHILD_CAT_EXISTS, id.toString()));
        }

        categoryRepository.delete(category);
    }
}
