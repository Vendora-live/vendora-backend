package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.util.List;

/** To the seller: one per store of a paid order. The seller's panel has no page for one product, so the cards open the orders. */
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
        return tr ? "Yeni bir siparişiniz var" : "You have a new order";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? bold("#" + orderNumber) + " numaralı sipariş kargolanmayı bekliyor."
                : "Order " + bold("#" + orderNumber) + " is waiting to be shipped.";
    }

    @Override
    protected String button(boolean tr) {
        return layout.button(layout.baseUrl() + "/corporate/orders", tr ? "Siparişi hazırla" : "Prepare the order");
    }

    @Override
    protected String details(boolean tr) {
        return cards(tr ? "Hazırlanacak ürünler" : "Items to prepare", items, item -> "/corporate/orders", tr);
    }
}
