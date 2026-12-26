package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.util.List;

import static com.vendora.mail.MailLayout.TABLE;
import static com.vendora.mail.MailLayout.escape;

/** One per package: shows only what is inside. */
class ShipmentCreatedMail extends MailTemplate {

    private final String orderNumber;
    private final String trackingNumber;
    private final String carrier;
    private final List<OrderMailItem> items;
    private final MailAddress address;

    ShipmentCreatedMail(MailLayout layout, String orderNumber, String trackingNumber, String carrier,
                        List<OrderMailItem> items, MailAddress address) {
        super(layout);
        this.orderNumber = orderNumber;
        this.trackingNumber = trackingNumber;
        this.carrier = carrier;
        this.items = items;
        this.address = address;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Siparişiniz Kargoya Verildi! #" : "Your Order Has Shipped! #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Siparişiniz yolda" : "Your order is on its way";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? bold("#" + orderNumber) + " numaralı siparişinizdeki aşağıdaki ürünler kargoya verildi."
                : "These items from your order " + bold("#" + orderNumber) + " have been shipped.";
    }

    @Override
    protected String button(boolean tr) {
        return orderButton(orderNumber, tr);
    }

    @Override
    protected String details(boolean tr) {
        return cards(tr ? "Paketinizdeki ürünler" : "In this package", items, tr)
                + layout.section(tr ? "Kargo bilgileri" : "Shipping details", TABLE
                        + layout.row(tr ? "Kargo firması" : "Carrier", escape(carrier))
                        + layout.row(tr ? "Takip numarası" : "Tracking number", escape(trackingNumber)) + "</table>")
                + address(address, tr);
    }
}
