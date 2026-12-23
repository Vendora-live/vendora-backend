package com.vendora.notification.internal;

import com.vendora.mail.EmailSender;
import com.vendora.mail.MailLayout;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** Pins the exact subject and HTML of the order, shipment and store mails (golden files under src/test/resources/mail-golden). */
class OrderMailHtmlTest {

    private static final List<OrderMailItem> ITEMS = List.of(
            new OrderMailItem("Blue Shirt", 2, new BigDecimal("19.99")),
            new OrderMailItem("Red Hat", 1, new BigDecimal("5.50")));

    private static final MailLayout LAYOUT = layout();

    private static MailLayout layout() {
        MailLayout layout = new MailLayout(mock(EmailSender.class));
        ReflectionTestUtils.setField(layout, "baseUrl", "http://localhost:4200");
        return layout;
    }

    private void check(String golden, String subject, MailTemplate template, String lang) throws IOException {
        Locale original = Locale.getDefault();
        try {
            for (Locale locale : List.of(Locale.US, Locale.forLanguageTag("tr-TR"))) {
                Locale.setDefault(locale);
                MailTemplate.Rendered mail = template.render(lang);
                assertEquals(subject, mail.subject());
                try (InputStream in = getClass().getResourceAsStream("/mail-golden/" + golden + ".html")) {
                    assertEquals(new String(in.readAllBytes(), StandardCharsets.UTF_8), mail.html());
                }
            }
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void order_confirmation_en() throws IOException {
        check("order-confirmation-en", "Order Confirmed #A1 - Vendora",
                new OrderConfirmationMail(LAYOUT, "A1", new BigDecimal("45.48"), ITEMS), "en");
    }

    @Test
    void order_confirmation_tr() throws IOException {
        check("order-confirmation-tr", "Siparişiniz Onaylandı #A1 - Vendora",
                new OrderConfirmationMail(LAYOUT, "A1", new BigDecimal("45.48"), ITEMS), "tr");
    }

    @Test
    void order_cancellation_en() throws IOException {
        check("order-cancellation-en", "Order Cancelled #A1 - Vendora",
                new OrderCancellationMail(LAYOUT, "A1", "Out of stock", "Stok yok"), "en");
    }

    @Test
    void order_cancellation_tr() throws IOException {
        check("order-cancellation-tr", "Siparişiniz İptal Edildi #A1 - Vendora",
                new OrderCancellationMail(LAYOUT, "A1", "Out of stock", "Stok yok"), "tr");
    }

    @Test
    void shipment_created_en() throws IOException {
        check("shipment-created-en", "Your Order Has Shipped! #A1 - Vendora",
                new ShipmentCreatedMail(LAYOUT, "A1", "TRK123", "Fast Cargo"), "en");
    }

    @Test
    void shipment_created_tr() throws IOException {
        check("shipment-created-tr", "Siparişiniz Kargoya Verildi! #A1 - Vendora",
                new ShipmentCreatedMail(LAYOUT, "A1", "TRK123", "Fast Cargo"), "tr");
    }

    @Test
    void order_delivered_en() throws IOException {
        check("order-delivered-en", "Order Delivered #A1 - Vendora",
                new OrderDeliveredMail(LAYOUT, "A1"), "en");
    }

    @Test
    void order_delivered_tr() throws IOException {
        check("order-delivered-tr", "Siparişiniz Teslim Edildi #A1 - Vendora",
                new OrderDeliveredMail(LAYOUT, "A1"), "tr");
    }

    @Test
    void new_order_for_store_en() throws IOException {
        check("store-new-order-en", "New Order #A1 - Vendora",
                new StoreNewOrderMail(LAYOUT, "A1", ITEMS), "en");
    }

    @Test
    void new_order_for_store_tr() throws IOException {
        check("store-new-order-tr", "Yeni Sipariş #A1 - Vendora",
                new StoreNewOrderMail(LAYOUT, "A1", ITEMS), "tr");
    }

    @Test
    void product_name_from_the_seller_is_escaped() {
        OrderMailItem evil = new OrderMailItem("<img src=x onerror=alert(1)> & Çay", 1, BigDecimal.TEN);

        String html = new StoreNewOrderMail(LAYOUT, "A1", List.of(evil)).render("tr").html();

        assertFalse(html.contains("<img src=x"));
        assertTrue(html.contains("&lt;img src=x onerror=alert(1)&gt; &amp; Çay"));
    }
}
