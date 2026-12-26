package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.math.BigDecimal;
import java.util.List;

import static com.vendora.mail.MailLayout.TABLE;

class RefundApprovedMail extends MailTemplate {

    private final String orderNumber;
    private final BigDecimal amount;
    private final OrderMailItem item;

    RefundApprovedMail(MailLayout layout, String orderNumber, BigDecimal amount, OrderMailItem item) {
        super(layout);
        this.orderNumber = orderNumber;
        this.amount = amount;
        this.item = item;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "İadeniz Onaylandı #" : "Refund Approved #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "İadeniz onaylandı" : "Your refund is approved";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? bold(money(amount, true)) + " birkaç iş günü içinde ödeme yaptığınız karta geri döner."
                : bold(money(amount, false)) + " will be back on the card you paid with within a few business days.";
    }

    @Override
    protected String button(boolean tr) {
        return layout.button(layout.baseUrl() + "/individual/refunds", tr ? "İadelerimi gör" : "View my refunds");
    }

    @Override
    protected String details(boolean tr) {
        return cards(tr ? "İade edilen ürün" : "Refunded item", List.of(item), tr)
                + layout.section(tr ? "İade bilgileri" : "Refund details", TABLE
                        + layout.row(tr ? "Sipariş numarası" : "Order number", "#" + orderNumber)
                        + layout.row(tr ? "İade tutarı" : "Refund amount", money(amount, tr)) + "</table>");
    }
}
