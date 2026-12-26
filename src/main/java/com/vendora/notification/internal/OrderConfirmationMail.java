package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.math.BigDecimal;
import java.util.List;

import static com.vendora.mail.MailLayout.TABLE;

class OrderConfirmationMail extends MailTemplate {

    /** Discount and shipping are shown only when there are any. */
    record Totals(BigDecimal discount, BigDecimal shipping, BigDecimal total) {
    }

    private final String orderNumber;
    private final Totals totals;
    private final List<OrderMailItem> items;
    private final MailAddress address;

    OrderConfirmationMail(MailLayout layout, String orderNumber, Totals totals, List<OrderMailItem> items, MailAddress address) {
        super(layout);
        this.orderNumber = orderNumber;
        this.totals = totals;
        this.items = items;
        this.address = address;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Siparişiniz Onaylandı #" : "Order Confirmed #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Siparişinizi aldık" : "We have your order";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? "Teşekkür ederiz. " + bold("#" + orderNumber) + " numaralı siparişiniz mağazalara iletildi. Kargoya verilince size yazacağız."
                : "Thank you. Your order " + bold("#" + orderNumber) + " is with the stores. We will write to you when it ships.";
    }

    @Override
    protected String button(boolean tr) {
        return orderButton(orderNumber, tr);
    }

    @Override
    protected String details(boolean tr) {
        String rows = "";
        if (totals.discount().signum() > 0) {
            rows += layout.row(tr ? "İndirim" : "Discount", "-" + money(totals.discount(), tr));
        }
        if (totals.shipping().signum() > 0) {
            rows += layout.row(tr ? "Kargo" : "Shipping", money(totals.shipping(), tr));
        }
        rows += layout.row(tr ? "Toplam" : "Total", "<span style=\"font-size:18px;\">" + money(totals.total(), tr) + "</span>");
        return cards(tr ? "Ürünler" : "Items", items, tr)
                + layout.section(tr ? "Ödeme" : "Payment", TABLE + rows + "</table>")
                + address(address, tr);
    }
}
