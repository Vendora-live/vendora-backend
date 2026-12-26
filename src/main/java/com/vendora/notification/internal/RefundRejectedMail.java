package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.util.List;

import static com.vendora.mail.MailLayout.escape;

class RefundRejectedMail extends MailTemplate {

    private final String orderNumber;
    /** The seller's words; may be missing. */
    private final String reason;
    private final OrderMailItem item;

    RefundRejectedMail(MailLayout layout, String orderNumber, String reason, OrderMailItem item) {
        super(layout);
        this.orderNumber = orderNumber;
        this.reason = reason;
        this.item = item;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "İade Talebiniz Reddedildi #" : "Refund Request Rejected #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "İade talebiniz reddedildi" : "Your refund request was rejected";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? "Mağaza, " + bold("#" + orderNumber) + " numaralı siparişinizdeki aşağıdaki ürünün iadesini kabul etmedi."
                : "The store did not accept the return of the item below from your order " + bold("#" + orderNumber) + ".";
    }

    @Override
    protected String button(boolean tr) {
        return layout.button(layout.baseUrl() + "/individual/refunds", tr ? "İadelerimi gör" : "View my refunds");
    }

    @Override
    protected String details(boolean tr) {
        String why = reason == null || reason.isBlank() ? ""
                : layout.section(tr ? "Mağazanın açıklaması" : "The store's explanation", layout.text(escape(reason)));
        return why + cards(tr ? "Ürün" : "Item", List.of(item), tr);
    }
}
