package com.vendora.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.vendora.catalog.domain.Category;
import com.vendora.catalog.domain.Product;
import com.vendora.store.domain.Store;
import com.vendora.account.domain.RoleType;
import com.vendora.catalog.internal.CategoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ProductFilterIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private CategoryRepository categoryRepository;

    private String tag;
    private Category shoes;
    private Category hats;
    private Product redShoe;
    private Product blueShoe;
    private Product redHat;

    @BeforeEach
    void seed() {
        tag = uid();
        Store store = createStore(createActiveUser(uid() + "@seller.com", "pass", RoleType.CORPORATE));
        shoes = category("Shoes " + tag);
        hats = category("Hats " + tag);
        redShoe = product(store, "Red Sneaker " + tag, shoes);
        blueShoe = product(store, "Blue Sneaker " + tag, shoes);
        redHat = product(store, "Red Cap " + tag, hats);
    }

    private Category category(String name) {
        Category c = new Category();
        c.setName(name);
        return categoryRepository.save(c);
    }

    private Product product(Store store, String name, Category category) {
        Product p = createProduct(store, new BigDecimal("10.00"));
        p.setName(name);
        p.setCategory(category);
        return productRepository.save(p);
    }

    private Set<Long> ids(String query) {
        ResponseEntity<JsonNode> response = restTemplate.getForEntity(
                "/api/products?pageNumber=0&pageSize=1000" + query, JsonNode.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        Set<Long> result = new HashSet<>();
        response.getBody().at("/payload/content").forEach(n -> result.add(n.get("id").asLong()));
        return result;
    }

    @Test
    void no_filter_returns_all_products() {
        Set<Long> all = ids("");
        assertTrue(all.containsAll(Set.of(redShoe.getId(), blueShoe.getId(), redHat.getId())));
        assertEquals(productRepository.count(), all.size());
    }

    @Test
    void search_is_case_insensitive_contains_on_name() {
        assertEquals(Set.of(redShoe.getId(), redHat.getId()), ids("&search=rEd " + "&categoryId=").stream()
                .filter(id -> Set.of(redShoe.getId(), blueShoe.getId(), redHat.getId()).contains(id))
                .collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of(redShoe.getId()), ids("&search= red sneaker " + tag.toUpperCase() + " "));
    }

    @Test
    void blank_search_means_no_filter() {
        assertEquals(ids(""), ids("&search=  "));
    }

    @Test
    void category_id_filters_by_equality() {
        assertEquals(Set.of(redShoe.getId(), blueShoe.getId()), ids("&categoryId=" + shoes.getId()));
        assertEquals(Set.of(redHat.getId()), ids("&categoryId=" + hats.getId()));
    }

    @Test
    void search_and_category_combine() {
        assertEquals(Set.of(redShoe.getId()), ids("&search=red&categoryId=" + shoes.getId()));
        assertEquals(Set.of(), ids("&search=cap&categoryId=" + shoes.getId()));
    }
}
