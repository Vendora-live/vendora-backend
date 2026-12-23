package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

class OrderDeliveredMail extends MailTemplate {

    private final String orderNumber;

    OrderDeliveredMail(MailLayout layout, String orderNumber) {
        super(layout);
        this.orderNumber = orderNumber;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Siparişiniz Teslim Edildi #" : "Order Delivered #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Siparişiniz Teslim Edildi! &#127881;" : "Order Delivered! &#127881;";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? "#" + orderNumber + " numaralı siparişiniz teslim edildi. Alışverişinizden memnun kalmanızı umuyoruz!"
                : "Your order " + bold("#" + orderNumber) + " has been delivered. We hope you love your purchase!";
    }

    @Override
    protected String button(boolean tr) {
        return layout.buildButton(layout.baseUrl() + "/individual/orders", tr ? "Yorum Yap" : "Leave a Review", "#f59e0b");
    }

    @Override
    protected String note(boolean tr) {
        return blueNote(tr ? "Siparişinizle ilgili herhangi bir sorun yaşarsanız lütfen destek ekibimizle iletişime geçin."
                : "If you have any issues with your order, please contact our support team.");
    }
}
