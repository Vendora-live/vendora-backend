package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

class ShipmentCreatedMail extends MailTemplate {

    private final String orderNumber;
    private final String trackingNumber;
    private final String carrier;

    ShipmentCreatedMail(MailLayout layout, String orderNumber, String trackingNumber, String carrier) {
        super(layout);
        this.orderNumber = orderNumber;
        this.trackingNumber = trackingNumber;
        this.carrier = carrier;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Siparişiniz Kargoya Verildi! #" : "Your Order Has Shipped! #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Siparişiniz Yolda! &#128666;" : "Your Order is On Its Way! &#128666;";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? "Harika haber! #" + orderNumber + " numaralı siparişiniz kargoya verildi."
                : "Great news! Your order " + bold("#" + orderNumber) + " has been shipped.";
    }

    @Override
    protected String details(boolean tr) {
        return sectionTitle(tr ? "Kargo Detayları" : "Shipment Details")
                + layout.buildInfoTable(
                        layout.buildInfoRow(tr ? "Kargo Firması" : "Cargo Firm", escape(carrier)),
                        layout.buildInfoRow(tr ? "Takip Numarası" : "Tracking Number",
                                "<span style=\"font-family:monospace;background:#f3f4f6;padding:3px 10px;"
                                        + "border-radius:6px;font-size:14px;color:#111827;\">" + escape(trackingNumber) + "</span>"));
    }

    @Override
    protected String note(boolean tr) {
        return greenNote(tr ? "Yukarıdaki takip numarasıyla kargo firmasının web sitesinden gönderinizi takip edebilirsiniz."
                : "You can track your shipment using the tracking number above on the cargo firm's website.");
    }
}
