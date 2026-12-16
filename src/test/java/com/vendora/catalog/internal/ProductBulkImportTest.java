package com.vendora.catalog.internal;

import com.vendora.catalog.dto.DtoBulkImportResponse;
import com.vendora.catalog.domain.Product;
import com.vendora.store.domain.Store;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.MessageType;
import com.vendora.review.internal.ReviewRepository;
import com.vendora.store.internal.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProductBulkImportTest {

    // Same text as the /api/products/csv-template download.
    private static final String HEADER = "name,sku,description,unitPrice,stockQuantity,categoryId";

    @Mock ProductRepository productRepository;
    @Mock StoreRepository storeRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock ProductImageRepository productImageRepository;
    @Mock IFileStorageService fileStorageService;
    @Mock ProductMapper productMapper;
    @Mock ReviewRepository reviewRepository;

    @InjectMocks ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        when(storeRepository.findByIdAndOwnerId(1L, 2L)).thenReturn(Optional.of(new Store()));
        when(productRepository.existsBySku(any())).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private DtoBulkImportResponse importCsv(String csv) {
        return productService.bulkImportProducts(
                new MockMultipartFile("file", "p.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), 1L, 2L);
    }

    @Test
    void acceptsDocumentedHeader() {
        DtoBulkImportResponse r = importCsv(HEADER + "\nShirt,SKU-1,Nice,19.90,5,\n");

        assertEquals(1, r.getSuccessCount());
        assertEquals(0, r.getFailCount());
    }

    @Test
    void headerIsCaseInsensitive() {
        DtoBulkImportResponse r = importCsv("NAME, SKU ,Description,UNITPRICE,stockquantity,CategoryId\nShirt,SKU-1,Nice,19.90,5,\n");

        assertEquals(1, r.getSuccessCount());
    }

    @Test
    void acceptsUtf8Bom() {
        DtoBulkImportResponse r = importCsv("\uFEFF" + HEADER + "\nShirt,SKU-1,Nice,19.90,5,\n");

        assertEquals(1, r.getSuccessCount());
    }

    @Test
    void rejectsWrongHeader() {
        BaseException ex = assertThrows(BaseException.class,
                () -> importCsv("name,sku,description,price,stockQuantity,categoryId\nShirt,SKU-1,Nice,19.90,5,\n"));
        assertEquals(MessageType.BULK_IMPORT_INVALID_HEADER, ex.getMessageType());

        ex = assertThrows(BaseException.class, () -> importCsv("name,sku,description,unitPrice,stockQuantity\n"));
        assertEquals(MessageType.BULK_IMPORT_INVALID_HEADER, ex.getMessageType());
    }

    @Test
    void badRowDoesNotStopOthers() {
        DtoBulkImportResponse r = importCsv(HEADER
                + "\nShirt,SKU-1,Nice,19.90,5,"
                + "\nBroken,SKU-2,Bad,not-a-number,5,"
                + "\nHat,SKU-3,Warm,9.90,2,\n");

        assertEquals(3, r.getTotalRows());
        assertEquals(2, r.getSuccessCount());
        assertEquals(1, r.getFailCount());
        assertFalse(r.getRows().get(1).isSuccess());
        assertTrue(r.getRows().get(2).isSuccess());
    }
}
