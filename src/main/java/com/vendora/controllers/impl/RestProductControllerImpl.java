package com.vendora.controllers.impl;

import com.vendora.controllers.IRestProductController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoProductRequest;
import com.vendora.dto.response.DtoBulkImportResponse;
import com.vendora.dto.response.DtoProduct;
import com.vendora.dto.response.DtoProductImage;
import com.vendora.entities.User;
import com.vendora.services.IProductService;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class RestProductControllerImpl extends RestBaseController implements IRestProductController {

    private final IProductService productService;

    @PostMapping()
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<DtoProduct> createProduct(@Valid @RequestBody DtoProductRequest input, @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(productService.createProduct(input, userId));
    }

    @PostMapping("/bulk-import")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public RootEntity<DtoBulkImportResponse> bulkImportProducts(
            @RequestParam("file") MultipartFile csvFile,
            @RequestParam("storeId") Long storeId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(productService.bulkImportProducts(csvFile, storeId, userId));
    }

    @GetMapping("/csv-template")
    @PreAuthorize("hasRole('CORPORATE')")
    @Override
    public ResponseEntity<byte[]> downloadCsvTemplate() {
        String csv = "name,sku,description,unitPrice,stockQuantity,categoryId\n" +
                     "Sample Product,SKU-001,Product description here,99.99,100,\n" +
                     "Another Product,SKU-002,Another description,49.99,50,1\n";
        byte[] bytes = csv.getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"vendora_products_template.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(bytes);
    }

    @GetMapping("/{id}")
    @Override
    public RootEntity<DtoProduct> findProductById(@PathVariable Long id) {
        return ok(productService.findProductById(id));
    }

    @GetMapping()
    @Override
    public RootEntity<RestPageableEntity<DtoProduct>> findAllProducts(@ModelAttribute RestPageableRequest request,
                                                                       @RequestParam(required = false) String search,
                                                                       @RequestParam(required = false) Long categoryId) {
        return ok(productService.findAllProducts(request, search, categoryId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@securityService.isProductOwner(authentication, #id)")
    @Override
    public RootEntity<DtoProduct> updateProductById(@PathVariable Long id, @Valid @RequestBody DtoProductRequest input, @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(productService.updateProductById(id, input, userId));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @securityService.isProductOwner(authentication, #id)")
    @Override
    public RootEntity<Void> deleteProductById(@PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        productService.deleteProductById(id, userId);
        return ok();
    }

    @GetMapping("/store/{storeId}")
    @Override
    public RootEntity<RestPageableEntity<DtoProduct>> findAllByStoreId(@PathVariable Long storeId, @ModelAttribute RestPageableRequest request) {
        return ok(productService.findAllByStoreId(storeId, request));
    }

    @PostMapping("/{id}/images")
    @PreAuthorize("@securityService.isProductOwner(authentication, #id)")
    @Override
    public RootEntity<List<DtoProductImage>> uploadImages(
            @PathVariable Long id,
            @RequestParam("files") List<MultipartFile> files,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(productService.uploadImages(id, files, userId));
    }

    @DeleteMapping("/{id}/images/{imageId}")
    @PreAuthorize("@securityService.isProductOwner(authentication, #id)")
    @Override
    public RootEntity<Void> deleteImage(
            @PathVariable Long id,
            @PathVariable Long imageId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        productService.deleteImage(id, imageId, userId);
        return ok();
    }

    @PatchMapping("/{id}/images/{imageId}/primary")
    @PreAuthorize("@securityService.isProductOwner(authentication, #id)")
    @Override
    public RootEntity<DtoProduct> setPrimaryImage(
            @PathVariable Long id,
            @PathVariable Long imageId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = ((User) userDetails).getId();
        return ok(productService.setPrimaryImage(id, imageId, userId));
    }
}
