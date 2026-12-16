package com.vendora.services.impl;

import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;
import com.vendora.dto.request.DtoProductRequest;
import com.vendora.dto.response.DtoBulkImportResponse;
import com.vendora.dto.response.DtoBulkImportRow;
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
import com.vendora.repositories.ProductSpecifications;
import com.vendora.repositories.ReviewRepository;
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

import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements IProductService {

    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final CategoryRepository categoryRepository;
    private final ProductImageRepository productImageRepository;
    private final IFileStorageService fileStorageService;
    private final ProductMapper productMapper;
    private final ReviewRepository reviewRepository;

    @Override
    @Transactional
    public DtoProduct createProduct(DtoProductRequest input, Long authenticatedUserId) {
        if (productRepository.existsBySku(input.getSku())) {
            throw new BaseException(new ErrorMessage(MessageType.SKU_ALREADY_EXISTS, input.getSku()));
        }

        Store store = storeRepository.findByIdAndOwnerId(input.getStoreId(), authenticatedUserId)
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

    @Override
    public DtoBulkImportResponse bulkImportProducts(MultipartFile csvFile, Long storeId, Long userId) {
        if (csvFile == null || csvFile.isEmpty()) {
            throw new BaseException(new ErrorMessage(MessageType.BULK_IMPORT_INVALID_FILE, ""));
        }

        Store store = storeRepository.findByIdAndOwnerId(storeId, userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.STORE_NOT_FOUND, storeId.toString())));

        List<DtoBulkImportRow> rows = new ArrayList<>();
        int rowNumber = 0;

        try (CSVReader reader = new CSVReader(new InputStreamReader(csvFile.getInputStream(), StandardCharsets.UTF_8))) {
            String[] header = reader.readNext();
            if (header == null) {
                throw new BaseException(new ErrorMessage(MessageType.BULK_IMPORT_INVALID_FILE, ""));
            }

            String[] expectedHeader = {"name", "sku", "description", "unitPrice", "stockQuantity", "categoryId"};
            // Excel puts an invisible BOM in front of the first column name
            if (header.length > 0 && header[0].startsWith("\uFEFF")) {
                header[0] = header[0].substring(1);
            }
            boolean headerValid = header.length == expectedHeader.length;
            for (int i = 0; headerValid && i < expectedHeader.length; i++) {
                headerValid = expectedHeader[i].equalsIgnoreCase(header[i].trim());
            }

            if (!headerValid) {
                throw new BaseException(new ErrorMessage(MessageType.BULK_IMPORT_INVALID_HEADER, ""));
            }

            String[] line;
            while ((line = reader.readNext()) != null) {
                rowNumber++;
                if (line.length < 5) {
                    rows.add(new DtoBulkImportRow(rowNumber, false, "", "", "Insufficient columns (need at least 5)"));
                    continue;
                }

                String name = line[0].trim();
                String sku = line[1].trim();
                String description = line[2].trim();
                String unitPriceStr = line[3].trim();
                String stockQtyStr = line[4].trim();
                String categoryIdStr = line.length > 5 ? line[5].trim() : "";

                if (name.isEmpty() || sku.isEmpty()) {
                    rows.add(new DtoBulkImportRow(rowNumber, false, sku, name, "Name and SKU are required"));
                    continue;
                }

                BigDecimal unitPrice;
                int stockQuantity;
                try {
                    unitPrice = new BigDecimal(unitPriceStr);
                    stockQuantity = Integer.parseInt(stockQtyStr);
                } catch (NumberFormatException e) {
                    rows.add(new DtoBulkImportRow(rowNumber, false, sku, name, "Invalid unitPrice or stockQuantity"));
                    continue;
                }

                if (unitPrice.compareTo(BigDecimal.ZERO) <= 0 || stockQuantity < 0) {
                    rows.add(new DtoBulkImportRow(rowNumber, false, sku, name, "unitPrice must be > 0 and stockQuantity >= 0"));
                    continue;
                }

                if (productRepository.existsBySku(sku)) {
                    rows.add(new DtoBulkImportRow(rowNumber, false, sku, name, "SKU already exists: " + sku));
                    continue;
                }

                Long categoryId = null;
                if (!categoryIdStr.isEmpty()) {
                    try {
                        categoryId = Long.parseLong(categoryIdStr);
                        final Long finalCategoryId = categoryId;
                        categoryRepository.findById(finalCategoryId)
                                .orElseThrow(() -> new IllegalArgumentException("Category not found: " + finalCategoryId));
                    } catch (NumberFormatException e) {
                        rows.add(new DtoBulkImportRow(rowNumber, false, sku, name, "Invalid categoryId"));
                        continue;
                    } catch (IllegalArgumentException e) {
                        rows.add(new DtoBulkImportRow(rowNumber, false, sku, name, e.getMessage()));
                        continue;
                    }
                }

                try {
                    Product product = new Product();
                    product.setName(name);
                    product.setSku(sku);
                    product.setDescription(description.isEmpty() ? null : description);
                    product.setUnitPrice(unitPrice);
                    product.setStockQuantity(stockQuantity);
                    product.setStore(store);

                    if (categoryId != null) {
                        final Long fCatId = categoryId;
                        Category category = categoryRepository.findById(fCatId).orElse(null);
                        product.setCategory(category);
                    }

                    productRepository.save(product);
                    rows.add(new DtoBulkImportRow(rowNumber, true, sku, name, null));
                } catch (Exception e) {
                    rows.add(new DtoBulkImportRow(rowNumber, false, sku, name, "Save failed: " + e.getMessage()));
                }
            }
        } catch (IOException | CsvValidationException e) {
            throw new BaseException(new ErrorMessage(MessageType.BULK_IMPORT_INVALID_FILE, e.getMessage()));
        }

        DtoBulkImportResponse response = new DtoBulkImportResponse();
        response.setTotalRows(rowNumber);
        response.setSuccessCount((int) rows.stream().filter(DtoBulkImportRow::isSuccess).count());
        response.setFailCount((int) rows.stream().filter(r -> !r.isSuccess()).count());
        response.setRows(rows);
        return response;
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
        return withRatings(List.of(productMapper.toDto(product))).get(0);
    }

    /** Fills averageRating (1 decimal) and reviewCount with one grouped query for the whole list. */
    private List<DtoProduct> withRatings(List<DtoProduct> products) {
        if (products.isEmpty()) return products;
        Map<Long, ReviewRepository.RatingStats> stats = reviewRepository
                .findRatingStats(products.stream().map(DtoProduct::getId).toList()).stream()
                .collect(Collectors.toMap(ReviewRepository.RatingStats::getProductId, Function.identity()));
        for (DtoProduct dto : products) {
            ReviewRepository.RatingStats s = stats.get(dto.getId());
            if (s == null) continue;
            dto.setAverageRating(Math.round(s.getAverage() * 10.0) / 10.0);
            dto.setReviewCount(s.getCount());
        }
        return products;
    }

    @Override
    public RestPageableEntity<DtoProduct> findAllProducts(RestPageableRequest request, String search, Long categoryId) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);
        Page<Product> productPage = productRepository.findAll(
                ProductSpecifications.nameContains(search).and(ProductSpecifications.inCategory(categoryId)), pageable);

        List<DtoProduct> dtoList = withRatings(productPage.getContent().stream()
                .map(productMapper::toDto)
                .toList());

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
        // null = leave stock alone, so an open form can't overwrite sales made meanwhile
        if (input.getStockQuantity() != null) {
            product.setStockQuantity(input.getStockQuantity());
        }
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

        List<DtoProduct> dtoList = withRatings(productPage.getContent().stream()
                .map(productMapper::toDto)
                .toList());

        return PagerUtil.toPageableResponse(productPage, dtoList);
    }

    @Override
    @Transactional
    public void reduceStock(Long productId, int quantity) {
        if (productRepository.decreaseStock(productId, quantity) == 0) {
            Product product = productRepository.findById(productId)
                    .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PRODUCT_NOT_FOUND, productId.toString())));
            throw new BaseException(new ErrorMessage(MessageType.INSUFFICIENT_STOCK, product.getName()));
        }
    }

    @Override
    @Transactional
    public void increaseStock(Long productId, int quantity) {
        if (productRepository.increaseStock(productId, quantity) == 0) {
            throw new BaseException(new ErrorMessage(MessageType.PRODUCT_NOT_FOUND, productId.toString()));
        }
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
