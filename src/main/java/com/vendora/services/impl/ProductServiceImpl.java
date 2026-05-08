package com.vendora.services.impl;

import com.vendora.dto.request.DtoProductRequest;
import com.vendora.dto.response.DtoProduct;
import com.vendora.dto.response.DtoProductImage;
import com.vendora.entities.Category;
import com.vendora.entities.Product;
import com.vendora.entities.ProductImage;
import com.vendora.entities.Store;
import com.vendora.mapper.ProductMapper;
import com.vendora.exception.BaseException;
import com.vendora.exception.ErrorMessage;
import com.vendora.exception.MessageType;
import com.vendora.repositories.CategoryRepository;
import com.vendora.repositories.ProductImageRepository;
import com.vendora.repositories.ProductRepository;
import com.vendora.repositories.StoreRepository;
import com.vendora.services.IFileStorageService;
import com.vendora.services.IProductService;
import com.vendora.utils.PagerUtil;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements IProductService {

    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final CategoryRepository categoryRepository;
    private final ProductImageRepository productImageRepository;
    private final IFileStorageService fileStorageService;
    private final ProductMapper productMapper;

    @Override
    @Transactional
    public DtoProduct createProduct(DtoProductRequest input, Long authenticatedUserId) {
        if (productRepository.existsBySku(input.getSku())) {
            throw new BaseException(new ErrorMessage(MessageType.SKU_ALREADY_EXISTS, input.getSku()));
        }

        Store store = storeRepository.findById(input.getStoreId())
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, input.getStoreId().toString())));

        Product product = new Product();
        BeanUtils.copyProperties(input, product);
        product.setStore(store);

        if (input.getCategoryId() != null) {
            Category category = categoryRepository.findById(input.getCategoryId())
                    .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CATEGORY_NOT_FOUND, input.getCategoryId().toString())));
            product.setCategory(category);
        }

        return productMapper.toDto(productRepository.save(product));
    }

    private Product getProductIfOwner(Long productId, Long userId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PRODUCT_NOT_FOUND, productId.toString())));

        if (!product.getStore().getOwner().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED_TRANSACTION, productId.toString()));
        }

        return product;
    }

    @Override
    public DtoProduct findProductById(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PRODUCT_NOT_FOUND, id.toString())));
        return productMapper.toDto(product);
    }

    @Override
    public RestPageableEntity<DtoProduct> findAllProducts(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);
        Page<Product> productPage = productRepository.findAll(pageable);

        List<DtoProduct> dtoList = productPage.getContent().stream()
                .map(productMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(productPage, dtoList);
    }

    @Override
    @Transactional
    public DtoProduct updateProductById(Long id, DtoProductRequest input, Long authenticatedUserId) {
        Product product = getProductIfOwner(id, authenticatedUserId);

        if (!product.getSku().equals(input.getSku()) && productRepository.existsBySku(input.getSku())) {
            throw new BaseException(new ErrorMessage(MessageType.SKU_ALREADY_EXISTS, input.getSku()));
        }

        product.setName(input.getName());
        product.setDescription(input.getDescription());
        product.setUnitPrice(input.getUnitPrice());
        product.setStockQuantity(input.getStockQuantity());
        product.setSku(input.getSku());

        if (input.getCategoryId() != null && (product.getCategory() == null || !product.getCategory().getId().equals(input.getCategoryId()))) {
            Category category = categoryRepository.findById(input.getCategoryId())
                    .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.CATEGORY_NOT_FOUND, input.getCategoryId().toString())));
            product.setCategory(category);
        }

        return productMapper.toDto(productRepository.save(product));
    }

    @Override
    @Transactional
    public void deleteProductById(Long id, Long authenticatedUserId) {
        Product product = getProductIfOwner(id, authenticatedUserId);
        product.getImages().forEach(img -> fileStorageService.delete(img.getImageUrl()));
        productRepository.delete(product);
    }

    @Override
    public RestPageableEntity<DtoProduct> findAllByStoreId(Long storeId, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);
        Page<Product> productPage = productRepository.findAllByStoreId(storeId, pageable);

        List<DtoProduct> dtoList = productPage.getContent().stream()
                .map(productMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(productPage, dtoList);
    }

    @Override
    @Transactional
    public void reduceStock(Long productId, int quantity) {
        Product product = productRepository.findById(productId).orElseThrow();
        if (product.getStockQuantity() < quantity) {
            throw new BaseException(new ErrorMessage(MessageType.INSUFFICIENT_STOCK, product.getName()));
        }
        product.setStockQuantity(product.getStockQuantity() - quantity);
        productRepository.save(product);
    }

    @Override
    @Transactional
    public void increaseStock(Long productId, int quantity) {
        Product product = productRepository.findById(productId).orElseThrow();
        product.setStockQuantity(product.getStockQuantity() + quantity);
        productRepository.save(product);
    }

    @Override
    @Transactional
    public List<DtoProductImage> uploadImages(Long productId, List<MultipartFile> files, Long authenticatedUserId) {
        Product product = getProductIfOwner(productId, authenticatedUserId);

        int existing = productImageRepository.countByProductId(productId);
        if (existing + files.size() > 6) {
            throw new BaseException(new ErrorMessage(MessageType.PRODUCT_IMAGE_LIMIT, productId.toString()));
        }

        boolean hasPrimary = product.getImages().stream().anyMatch(ProductImage::isPrimary);
        int order = existing;

        for (MultipartFile file : files) {
            String url = fileStorageService.store(file, "products/" + productId);
            ProductImage img = new ProductImage();
            img.setProduct(product);
            img.setImageUrl(url);
            img.setDisplayOrder(order++);
            img.setPrimary(!hasPrimary);
            hasPrimary = true;
            productImageRepository.save(img);
        }

        return productImageRepository.findAllByProductId(productId).stream()
                .map(productMapper::toImageDto)
                .toList();
    }

    @Override
    @Transactional
    public void deleteImage(Long productId, Long imageId, Long authenticatedUserId) {
        getProductIfOwner(productId, authenticatedUserId);

        ProductImage image = productImageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.IMAGE_NOT_FOUND, imageId.toString())));

        boolean wasPrimary = image.isPrimary();
        fileStorageService.delete(image.getImageUrl());
        productImageRepository.delete(image);

        if (wasPrimary) {
            productImageRepository.findAllByProductId(productId).stream()
                    .findFirst()
                    .ifPresent(next -> {
                        next.setPrimary(true);
                        productImageRepository.save(next);
                    });
        }
    }

    @Override
    @Transactional
    public DtoProduct setPrimaryImage(Long productId, Long imageId, Long authenticatedUserId) {
        Product product = getProductIfOwner(productId, authenticatedUserId);

        productImageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.IMAGE_NOT_FOUND, imageId.toString())));

        product.getImages().forEach(img -> {
            img.setPrimary(img.getId().equals(imageId));
            productImageRepository.save(img);
        });

        return productMapper.toDto(productRepository.findById(productId).orElseThrow());
    }
}
