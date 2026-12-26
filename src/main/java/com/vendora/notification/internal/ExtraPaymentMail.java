package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.math.BigDecimal;

/** Money no order was waiting for: paid twice, or paid after the order was cancelled. */
class ExtraPaymentMail extends MailTemplate {

    private final String orderNumber;
    private final BigDecimal amount;

    ExtraPaymentMail(MailLayout layout, String orderNumber, BigDecimal amount) {
        super(layout);
        this.orderNumber = orderNumber;
        this.amount = amount;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Fazla Ödemeniz İade Edildi #" : "Extra Payment Returned #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Fazla ödemeniz iade edildi" : "Your extra payment has been returned";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? bold("#" + orderNumber) + " numaralı siparişiniz için fazladan alınan " + bold(money(amount, true))
                + " size geri gönderildi. Birkaç iş günü içinde ödeme yaptığınız karta geçer. Sizin bir şey yapmanız gerekmiyor."
                : bold(money(amount, false)) + " was taken for your order " + bold("#" + orderNumber)
                + " that was not due, so we sent it back. It will be on the card you paid with within a few business days."
                + " There is nothing you need to do.";
    }

    @Override
    protected String button(boolean tr) {
        return orderButton(orderNumber, tr);
    }
}
