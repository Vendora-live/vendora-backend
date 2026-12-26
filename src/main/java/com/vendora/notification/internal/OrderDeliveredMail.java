package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.util.List;

/** One per package, like {@link ShipmentCreatedMail}. */
class OrderDeliveredMail extends MailTemplate {

    private final String orderNumber;
    private final List<OrderMailItem> items;

    OrderDeliveredMail(MailLayout layout, String orderNumber, List<OrderMailItem> items) {
        super(layout);
        this.orderNumber = orderNumber;
        this.items = items;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Siparişiniz Teslim Edildi #" : "Order Delivered #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Siparişiniz teslim edildi" : "Your order has been delivered";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? bold("#" + orderNumber) + " numaralı siparişinizdeki aşağıdaki ürünler teslim edildi. Nasıl buldunuz?"
                : "These items from your order " + bold("#" + orderNumber) + " have been delivered. How do you like them?";
    }

    @Override
    protected String button(boolean tr) {
        return layout.button(layout.baseUrl() + "/individual/orders/" + orderNumber + "?review=1",
                tr ? "Ürünleri değerlendir" : "Write a review");
    }

    @Override
    protected String details(boolean tr) {
        return cards(tr ? "Teslim edilen ürünler" : "Delivered items", items, tr);
    }
}
