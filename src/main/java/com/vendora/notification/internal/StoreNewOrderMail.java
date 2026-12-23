package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.util.List;

/** To the seller: one per store of a paid order. */
class StoreNewOrderMail extends MailTemplate {

    private final String orderNumber;
    private final List<OrderMailItem> items;

    StoreNewOrderMail(MailLayout layout, String orderNumber, List<OrderMailItem> items) {
        super(layout);
        this.orderNumber = orderNumber;
        this.items = items;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Yeni Sipariş #" : "New Order #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Yeni Sipariş Alındı! &#128717;" : "New Order Received! &#128717;";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? "#" + orderNumber + " numaralı yeni bir siparişiniz işlem bekliyor."
                : "You have a new order " + bold("#" + orderNumber) + " waiting to be processed.";
    }

    @Override
    protected String details(boolean tr) {
        return sectionTitle(tr ? "Sipariş Ürünleri" : "Order Items") + itemsTable(items, tr);
    }

    @Override
    protected String button(boolean tr) {
        return layout.buildButton(layout.baseUrl() + "/corporate/orders", tr ? "Siparişi İşle" : "Process Order", "#4f46e5");
    }
}
