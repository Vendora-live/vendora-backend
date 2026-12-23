package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.math.BigDecimal;
import java.util.List;

class OrderConfirmationMail extends MailTemplate {

    private final String orderNumber;
    private final BigDecimal total;
    private final List<OrderMailItem> items;

    OrderConfirmationMail(MailLayout layout, String orderNumber, BigDecimal total, List<OrderMailItem> items) {
        super(layout);
        this.orderNumber = orderNumber;
        this.total = total;
        this.items = items;
    }

    @Override
    protected String subject(boolean tr) {
        return (tr ? "Siparişiniz Onaylandı #" : "Order Confirmed #") + orderNumber + " - Vendora";
    }

    @Override
    protected String title(boolean tr) {
        return tr ? "Siparişiniz Onaylandı! &#9989;" : "Order Confirmed! &#9989;";
    }

    @Override
    protected String intro(boolean tr) {
        return tr ? "Satın alımınız için teşekkür ederiz! Siparişiniz alındı ve işleme alınıyor."
                : "Thank you for your purchase! Your order has been received and is being processed.";
    }

    @Override
    protected String details(boolean tr) {
        return sectionTitle(tr ? "Sipariş Özeti" : "Order Summary")
                + itemsTable(items, tr)
                + layout.buildDivider()
                + layout.buildInfoTable(
                        layout.buildInfoRow(tr ? "Sipariş Numarası" : "Order Number", "#" + orderNumber),
                        layout.buildInfoRow(tr ? "Toplam Tutar" : "Total Amount", money(total, tr)));
    }

    @Override
    protected String note(boolean tr) {
        return greenNote(tr ? "&#128666; Siparişiniz kargoya verildiğinde takip bilgisiyle birlikte sizi bilgilendireceğiz."
                : "&#128666; We will notify you when your order is shipped with tracking information.");
    }
}
