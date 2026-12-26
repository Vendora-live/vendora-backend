package com.vendora.mail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MailLayoutTest {

    private final MailLayout layout = MailLayouts.standard(null);

    /** A mail has no page of its own to resolve against: every address must be complete. */
    @ParameterizedTest
    @CsvSource({
            "/uploads/products/5/a.jpg,     http://localhost:8080/uploads/products/5/a.jpg",
            "iPhone-15-Pro.jpg,             http://localhost:8080/uploads/iPhone-15-Pro.jpg",
            "categories/phone.jfif,         http://localhost:4200/assets/images/categories/phone.jfif",
            "assets/images/a.png,           http://localhost:4200/assets/images/a.png",
            "https://cdn.test/a.jpg,        https://cdn.test/a.jpg"
    })
    void everyStoredImageBecomesAFullAddress(String stored, String expected) {
        assertEquals(expected, layout.imageUrl(stored));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void aProductWithoutImageHasNoAddress(String stored) {
        assertNull(layout.imageUrl(stored));
    }

    @Test
    void footerLinksToInstagramAndTheContactAddress() {
        String html = layout.page("tr", "Başlık", "Giriş");

        assertTrue(html.contains("<a href=\"https://www.instagram.com/vendora\"><img src=\"http://localhost:8080/instagram.png\""));
        assertTrue(html.contains("href=\"mailto:help@vendora.test\""));
        assertTrue(html.contains("<img src=\"http://localhost:8080/logo.png\""));
    }

    @Test
    void anUnsetContactLeavesNothingBehind() {
        String html = MailLayouts.withoutContact().page("tr", "Başlık", "Giriş");

        assertFalse(html.contains("nstagram"));
        assertFalse(html.contains("mailto:"));
        assertFalse(html.contains("Sorunuz mu var?"));
        assertTrue(html.contains("lütfen yanıtlamayın"));
    }
}
