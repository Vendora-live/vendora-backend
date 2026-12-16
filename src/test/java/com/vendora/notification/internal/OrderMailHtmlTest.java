package com.vendora.notification.internal;

import com.vendora.mail.EmailSender;
import com.vendora.mail.MailLayout;
import com.vendora.notification.OrderMailItem;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Pins the exact subject and HTML of the order, shipment and store mails (golden files under src/test/resources/mail-golden). */
class OrderMailHtmlTest {

    private static final List<OrderMailItem> ITEMS = List.of(
            new OrderMailItem("Blue Shirt", 2, new BigDecimal("19.99")),
            new OrderMailItem("Red Hat", 1, new BigDecimal("5.50")));

    private void check(String golden, String subject, Consumer<EmailServiceImpl> send) throws IOException {
        Locale original = Locale.getDefault();
        try {
            for (Locale locale : List.of(Locale.US, Locale.forLanguageTag("tr-TR"))) {
                Locale.setDefault(locale);
                checkWithDefaultLocale(golden, subject, send);
            }
        } finally {
            Locale.setDefault(original);
        }
    }

    private void checkWithDefaultLocale(String golden, String subject, Consumer<EmailServiceImpl> send) throws IOException {
        EmailSender sender = mock(EmailSender.class);
        MailLayout layout = new MailLayout(sender);
        ReflectionTestUtils.setField(layout, "baseUrl", "http://localhost:4200");
        EmailServiceImpl service = new EmailServiceImpl(layout);

        send.accept(service);

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        verify(sender).send(org.mockito.ArgumentMatchers.eq("u@test.com"), subjectCaptor.capture(), htmlCaptor.capture());
        assertEquals(subject, subjectCaptor.getValue());
        try (InputStream in = getClass().getResourceAsStream("/mail-golden/" + golden + ".html")) {
            assertEquals(new String(in.readAllBytes(), StandardCharsets.UTF_8), htmlCaptor.getValue());
        }
    }

    @Test
    void order_confirmation_en() throws IOException {
        check("order-confirmation-en", "Order Confirmed #A1 - Vendora",
                s -> s.sendOrderConfirmationEmail("u@test.com", "A1", new BigDecimal("45.48"), ITEMS, "en"));
    }

    @Test
    void order_confirmation_tr() throws IOException {
        check("order-confirmation-tr", "Siparişiniz Onaylandı #A1 - Vendora",
                s -> s.sendOrderConfirmationEmail("u@test.com", "A1", new BigDecimal("45.48"), ITEMS, "tr"));
    }

    @Test
    void order_cancellation_en() throws IOException {
        check("order-cancellation-en", "Order Cancelled #A1 - Vendora",
                s -> s.sendOrderCancellationEmail("u@test.com", "A1", "Out of stock", "en"));
    }

    @Test
    void order_cancellation_tr() throws IOException {
        check("order-cancellation-tr", "Siparişiniz İptal Edildi #A1 - Vendora",
                s -> s.sendOrderCancellationEmail("u@test.com", "A1", "Stok yok", "tr"));
    }

    @Test
    void shipment_created_en() throws IOException {
        check("shipment-created-en", "Your Order Has Shipped! #A1 - Vendora",
                s -> s.sendShipmentCreatedEmail("u@test.com", "A1", "TRK123", "Fast Cargo", "en"));
    }

    @Test
    void shipment_created_tr() throws IOException {
        check("shipment-created-tr", "Siparişiniz Kargoya Verildi! #A1 - Vendora",
                s -> s.sendShipmentCreatedEmail("u@test.com", "A1", "TRK123", "Fast Cargo", "tr"));
    }

    @Test
    void order_delivered_en() throws IOException {
        check("order-delivered-en", "Order Delivered #A1 - Vendora",
                s -> s.sendOrderDeliveredEmail("u@test.com", "A1", "en"));
    }

    @Test
    void order_delivered_tr() throws IOException {
        check("order-delivered-tr", "Siparişiniz Teslim Edildi #A1 - Vendora",
                s -> s.sendOrderDeliveredEmail("u@test.com", "A1", "tr"));
    }

    @Test
    void new_order_for_store_en() throws IOException {
        check("store-new-order-en", "New Order #A1 - Vendora",
                s -> s.sendNewOrderNotificationToStore("u@test.com", "A1", ITEMS, "en"));
    }

    @Test
    void new_order_for_store_tr() throws IOException {
        check("store-new-order-tr", "Yeni Sipariş #A1 - Vendora",
                s -> s.sendNewOrderNotificationToStore("u@test.com", "A1", ITEMS, "tr"));
    }
}
