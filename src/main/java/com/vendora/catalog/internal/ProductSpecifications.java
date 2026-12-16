package com.vendora.catalog.internal;

import com.vendora.catalog.domain.Product;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    /** Case-insensitive "contains" on the product name; null or blank means no filter. */
    public static Specification<Product> nameContains(String search) {
        if (search == null || search.isBlank()) {
            return Specification.where(null);
        }
        String pattern = "%" + search.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("name")), pattern, '\\');
    }

    /** Equality on the product's category id; null means no filter. */
    public static Specification<Product> inCategory(Long categoryId) {
        if (categoryId == null) {
            return Specification.where(null);
        }
        return (root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId);
    }
}
