package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

class OrderCancellationMail extends MailTemplate {

    private final String orderNumber;
    private final String reasonEn;
    private final String reasonTr;

    OrderCancellationMail(MailLayout layout, String orderNumber, String reasonEn, String reasonTr) {
        super(layout);
        this.orderNumber = orderNumber;
        this.reasonEn = reasonEn;
        this.reasonTr = reasonTr;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Siparişiniz İptal Edildi #" : "Order Cancelled #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Siparişiniz iptal edildi" : "Your order has been cancelled";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? bold("#" + orderNumber) + " numaralı siparişiniz iptal edildi.<br>Neden: " + reasonTr
                : "Your order " + bold("#" + orderNumber) + " has been cancelled.<br>Reason: " + reasonEn;
    }

    @Override
    protected String button(boolean tr) {
        return orderButton(orderNumber, tr);
    }

    @Override
    protected String details(boolean tr) {
        return layout.note(tr ? "Bu sipariş için ödeme yaptıysanız, para 3-5 iş günü içinde kartınıza geri döner."
                : "If you paid for this order, the money will be back on your card within 3-5 business days.");
    }
}
