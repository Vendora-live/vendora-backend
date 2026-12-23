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
        return tr ? "Sipariş İptal Edildi" : "Order Cancelled";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? "#" + orderNumber + " numaralı siparişiniz iptal edildi."
                : "Your order " + bold("#" + orderNumber) + " has been cancelled.";
    }

    @Override
    protected String note(boolean tr) {
        return layout.buildAlert(tr ? "Neden: " + reasonTr : "Reason: " + reasonEn, "#fef2f2", "#ef4444", "#991b1b")
                + blueNote(tr ? "Bu sipariş için ödeme yaptıysanız, iade işleminiz 3-5 iş günü içinde gerçekleştirilecektir."
                        : "If you paid for this order, a refund will be processed within 3-5 business days.");
    }
}
