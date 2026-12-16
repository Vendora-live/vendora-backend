package com.vendora.catalog.internal;

import com.vendora.catalog.dto.DtoProductRequest;
import com.vendora.catalog.domain.Product;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.User;
import com.vendora.review.internal.ReviewRepository;
import com.vendora.store.internal.StoreRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock ProductRepository productRepository;
    @Mock StoreRepository storeRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock ProductImageRepository productImageRepository;
    @Mock IFileStorageService fileStorageService;
    @Mock ProductMapper productMapper;
    @Mock ReviewRepository reviewRepository;

    @InjectMocks ProductServiceImpl productService;

    private Product ownedProduct(int stock) {
        User owner = new User();
        owner.setId(7L);
        Store store = new Store();
        store.setOwner(owner);
        Product product = new Product();
        product.setId(1L);
        product.setSku("SKU-1");
        product.setName("Old");
        product.setStockQuantity(stock);
        product.setStore(store);
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
        return product;
    }

    private DtoProductRequest request(Integer stock) {
        DtoProductRequest input = new DtoProductRequest();
        input.setName("New name");
        input.setSku("SKU-1");
        input.setUnitPrice(new BigDecimal("12.00"));
        input.setStockQuantity(stock);
        return input;
    }

    @Test
    void updateWithoutStockKeepsCurrentStock() {
        Product product = ownedProduct(42);

        productService.updateProductById(1L, request(null), 7L);

        assertEquals("New name", product.getName());
        assertEquals(42, product.getStockQuantity());
    }

    @Test
    void updateWithStockOverwritesStock() {
        Product product = ownedProduct(42);

        productService.updateProductById(1L, request(5), 7L);

        assertEquals(5, product.getStockQuantity());
    }
}
