package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;
import com.vendora.mail.MailLayouts;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pins the exact subject and HTML of the order, shipment, store and refund mails (golden files under src/test/resources/mail-golden). */
class OrderMailHtmlTest {

    private static final OrderMailItem SHIRT = new OrderMailItem(7L, "/uploads/products/7/a.jpg", "Blue Store", "Blue Shirt",
            2, new BigDecimal("19.99"));
    private static final OrderMailItem HAT = new OrderMailItem(8L, null, "Red Store", "Red Hat", 1, new BigDecimal("5.50"));
    private static final List<OrderMailItem> ITEMS = List.of(SHIRT, HAT);
    private static final MailAddress ADDRESS = new MailAddress("Ada Kaya", "Kadıköy", "İstanbul");
    private static final OrderConfirmationMail.Totals TOTALS =
            new OrderConfirmationMail.Totals(new BigDecimal("5.00"), new BigDecimal("30.00"), new BigDecimal("1070.48"));

    private static final MailLayout LAYOUT = MailLayouts.standard(null);

    private void check(String golden, String subject, MailTemplate template, String lang) throws IOException {
        Locale original = Locale.getDefault();
        try {
            for (Locale locale : List.of(Locale.US, Locale.forLanguageTag("tr-TR"))) {
                Locale.setDefault(locale);
                MailTemplate.Rendered mail = template.render(lang);
                assertEquals(subject, mail.subject());
                try (InputStream in = getClass().getResourceAsStream("/mail-golden/" + golden + ".html")) {
                    assertEquals(new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n"), mail.html());
                }
            }
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void order_confirmation_en() throws IOException {
        check("order-confirmation-en", "Order Confirmed #A1 - Vendora",
                new OrderConfirmationMail(LAYOUT, "A1", TOTALS, ITEMS, ADDRESS), "en");
    }

    @Test
    void order_confirmation_tr() throws IOException {
        check("order-confirmation-tr", "Siparişiniz Onaylandı #A1 - Vendora",
                new OrderConfirmationMail(LAYOUT, "A1", TOTALS, ITEMS, ADDRESS), "tr");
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
                new ShipmentCreatedMail(LAYOUT, "A1", "TRK123", "Fast Cargo", List.of(SHIRT), ADDRESS), "en");
    }

    @Test
    void shipment_created_tr() throws IOException {
        check("shipment-created-tr", "Siparişiniz Kargoya Verildi! #A1 - Vendora",
                new ShipmentCreatedMail(LAYOUT, "A1", "TRK123", "Fast Cargo", List.of(SHIRT), ADDRESS), "tr");
    }

    @Test
    void order_delivered_en() throws IOException {
        check("order-delivered-en", "Order Delivered #A1 - Vendora",
                new OrderDeliveredMail(LAYOUT, "A1", List.of(SHIRT)), "en");
    }

    @Test
    void order_delivered_tr() throws IOException {
        check("order-delivered-tr", "Siparişiniz Teslim Edildi #A1 - Vendora",
                new OrderDeliveredMail(LAYOUT, "A1", List.of(SHIRT)), "tr");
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
    void refund_approved_en() throws IOException {
        check("refund-approved-en", "Refund Approved #A1 - Vendora",
                new RefundApprovedMail(LAYOUT, "A1", new BigDecimal("39.98"), SHIRT), "en");
    }

    @Test
    void refund_approved_tr() throws IOException {
        check("refund-approved-tr", "İadeniz Onaylandı #A1 - Vendora",
                new RefundApprovedMail(LAYOUT, "A1", new BigDecimal("39.98"), SHIRT), "tr");
    }

    @Test
    void refund_rejected_en() throws IOException {
        check("refund-rejected-en", "Refund Request Rejected #A1 - Vendora",
                new RefundRejectedMail(LAYOUT, "A1", "Worn & washed", SHIRT), "en");
    }

    @Test
    void refund_rejected_tr() throws IOException {
        check("refund-rejected-tr", "İade Talebiniz Reddedildi #A1 - Vendora",
                new RefundRejectedMail(LAYOUT, "A1", "Ürün kullanılmış", SHIRT), "tr");
    }

    @Test
    void extra_payment_en() throws IOException {
        check("extra-payment-en", "Extra Payment Returned #A1 - Vendora",
                new ExtraPaymentMail(LAYOUT, "A1", new BigDecimal("39.98")), "en");
    }

    @Test
    void extra_payment_tr() throws IOException {
        check("extra-payment-tr", "Fazla Ödemeniz İade Edildi #A1 - Vendora",
                new ExtraPaymentMail(LAYOUT, "A1", new BigDecimal("39.98")), "tr");
    }

    @Test
    void a_rejection_without_a_reason_has_no_empty_heading() {
        for (String reason : new String[]{null, " "}) {
            String html = new RefundRejectedMail(LAYOUT, "A1", reason, SHIRT).render("tr").html();
            assertFalse(html.contains("Mağazanın açıklaması"));
        }
    }

    @Test
    void the_reason_from_the_seller_is_escaped() {
        String html = new RefundRejectedMail(LAYOUT, "A1", "<script>x</script>", SHIRT).render("tr").html();

        assertFalse(html.contains("<script>"));
    }

    @Test
    void a_long_product_name_is_shortened() {
        OrderMailItem item = new OrderMailItem(1L, null, "Store", "x".repeat(200), 1, BigDecimal.TEN);

        String html = new OrderDeliveredMail(LAYOUT, "A1", List.of(item)).render("tr").html();

        assertTrue(html.contains(">" + "x".repeat(79) + "…<"));
    }

    @Test
    void no_discount_and_no_shipping_leave_only_the_total() {
        var totals = new OrderConfirmationMail.Totals(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN);

        String html = new OrderConfirmationMail(LAYOUT, "A1", totals, ITEMS, ADDRESS).render("tr").html();

        assertFalse(html.contains("İndirim"));
        assertFalse(html.contains(">Kargo<"));
        assertTrue(html.contains("10,00 TL"));
    }

    @Test
    void product_name_from_the_seller_is_escaped() {
        OrderMailItem evil = new OrderMailItem(1L, "a\"onerror=\"alert(1).jpg", "<b>Store</b>",
                "<img src=x onerror=alert(1)> & Çay", 1, BigDecimal.TEN);

        String html = new StoreNewOrderMail(LAYOUT, "A1", List.of(evil)).render("tr").html();

        assertFalse(html.contains("<img src=x"));
        assertFalse(html.contains("<b>Store</b>"));
        assertFalse(html.contains("\"onerror="));
        assertTrue(html.contains("&lt;img src=x onerror=alert(1)&gt; &amp; Çay"));
    }
}
