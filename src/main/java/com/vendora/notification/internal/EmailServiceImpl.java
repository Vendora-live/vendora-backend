package com.vendora.notification.internal;

import com.vendora.notification.OrderMailItem;
import com.vendora.mail.MailLayout;
import com.vendora.notification.IEmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements IEmailService {

    private final MailLayout layout;

    /** Amount in the mail's language, independent of the server locale: tr "39,98 TL", en "39.98 TL". */
    private static String money(BigDecimal amount, boolean tr) {
        return String.format(tr ? Locale.forLanguageTag("tr") : Locale.ENGLISH, "%.2f TL", amount);
    }

    private String buildOrderItemsTable(List<OrderMailItem> items, String lang) {
        boolean tr = MailLayout.isTr(lang);
        StringBuilder sb = new StringBuilder();
        sb.append("<table class=\"items-table\">")
                .append("<tr>")
                .append("<th style=\"text-align:left;\">").append(tr ? "Ürün" : "Product").append("</th>")
                .append("<th style=\"text-align:center;\">").append(tr ? "Adet" : "Qty").append("</th>")
                .append("<th style=\"text-align:right;\">").append(tr ? "Fiyat" : "Price").append("</th>")
                .append("</tr>");

        for (OrderMailItem item : items) {
            BigDecimal subtotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
            sb.append("<tr>")
                    .append("<td>").append(item.productName()).append("</td>")
                    .append("<td style=\"text-align:center;\">").append(item.quantity()).append("</td>")
                    .append("<td style=\"text-align:right;\">").append(money(subtotal, tr)).append("</td>")
                    .append("</tr>");
        }

        sb.append("</table>");
        return sb.toString();
    }

    // ─── ORDER EMAILS ─────────────────────────────────────────────────────────

    @Override
    @Async
    public void sendOrderConfirmationEmail(String toEmail, String orderNumber,
                                           BigDecimal totalAmount, List<OrderMailItem> items, String lang) {
        boolean tr = MailLayout.isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Siparişiniz Onaylandı! &#9989;" : "Order Confirmed! &#9989;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Satın alımınız için teşekkür ederiz! Siparişiniz alındı ve işleme alınıyor."
                      : "Thank you for your purchase! Your order has been received and is being processed.")
                + "</p>"
                + layout.buildDivider()
                + "<p style=\"color:#374151;font-size:15px;font-weight:600;margin:0 0 12px;\">"
                + (tr ? "Sipariş Özeti" : "Order Summary") + "</p>"
                + buildOrderItemsTable(items, lang)
                + layout.buildDivider()
                + layout.buildInfoTable(
                        layout.buildInfoRow(tr ? "Sipariş Numarası" : "Order Number", "#" + orderNumber),
                        layout.buildInfoRow(tr ? "Toplam Tutar" : "Total Amount", money(totalAmount, tr)))
                + layout.buildDivider()
                + layout.buildAlert((tr ? "&#128666; Siparişiniz kargoya verildiğinde takip bilgisiyle birlikte sizi bilgilendireceğiz."
                                 : "&#128666; We will notify you when your order is shipped with tracking information."),
                "#f0fdf4", "#22c55e", "#166534");

        String subject = tr ? "Siparişiniz Onaylandı #" + orderNumber + " - Vendora"
                            : "Order Confirmed #" + orderNumber + " - Vendora";
        layout.send(toEmail, subject, layout.buildBase(content, lang));
    }

    @Override
    @Async
    public void sendOrderCancellationEmail(String toEmail, String orderNumber, String reason, String lang) {
        boolean tr = MailLayout.isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Sipariş İptal Edildi" : "Order Cancelled") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "#" + orderNumber + " numaralı siparişiniz iptal edildi."
                      : "Your order <b style=\"color:#111827;\">#" + orderNumber + "</b> has been cancelled.")
                + "</p>"
                + layout.buildDivider()
                + layout.buildAlert((tr ? "Neden: " : "Reason: ") + reason, "#fef2f2", "#ef4444", "#991b1b")
                + layout.buildAlert(tr ? "Bu sipariş için ödeme yaptıysanız, iade işleminiz 3-5 iş günü içinde gerçekleştirilecektir."
                               : "If you paid for this order, a refund will be processed within 3-5 business days.",
                "#eff6ff", "#3b82f6", "#1e40af");

        String subject = tr ? "Siparişiniz İptal Edildi #" + orderNumber + " - Vendora"
                            : "Order Cancelled #" + orderNumber + " - Vendora";
        layout.send(toEmail, subject, layout.buildBase(content, lang));
    }

    // ─── SHIPMENT EMAILS ──────────────────────────────────────────────────────

    @Override
    @Async
    public void sendShipmentCreatedEmail(String toEmail, String orderNumber,
                                         String trackingNumber, String cargoFirm, String lang) {
        boolean tr = MailLayout.isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Siparişiniz Yolda! &#128666;" : "Your Order is On Its Way! &#128666;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Harika haber! #" + orderNumber + " numaralı siparişiniz kargoya verildi."
                      : "Great news! Your order <b style=\"color:#111827;\">#" + orderNumber + "</b> has been shipped.")
                + "</p>"
                + layout.buildDivider()
                + "<p style=\"color:#374151;font-size:15px;font-weight:600;margin:0 0 12px;\">"
                + (tr ? "Kargo Detayları" : "Shipment Details") + "</p>"
                + layout.buildInfoTable(
                        layout.buildInfoRow(tr ? "Kargo Firması" : "Cargo Firm", cargoFirm),
                        layout.buildInfoRow(tr ? "Takip Numarası" : "Tracking Number",
                                "<span style=\"font-family:monospace;background:#f3f4f6;padding:3px 10px;"
                                        + "border-radius:6px;font-size:14px;color:#111827;\">" + trackingNumber + "</span>"))
                + layout.buildDivider()
                + layout.buildAlert(tr ? "Yukarıdaki takip numarasıyla kargo firmasının web sitesinden gönderinizi takip edebilirsiniz."
                               : "You can track your shipment using the tracking number above on the cargo firm's website.",
                "#f0fdf4", "#22c55e", "#166534");

        String subject = tr ? "Siparişiniz Kargoya Verildi! #" + orderNumber + " - Vendora"
                            : "Your Order Has Shipped! #" + orderNumber + " - Vendora";
        layout.send(toEmail, subject, layout.buildBase(content, lang));
    }

    @Override
    @Async
    public void sendOrderDeliveredEmail(String toEmail, String orderNumber, String lang) {
        boolean tr = MailLayout.isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Siparişiniz Teslim Edildi! &#127881;" : "Order Delivered! &#127881;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "#" + orderNumber + " numaralı siparişiniz teslim edildi. Alışverişinizden memnun kalmanızı umuyoruz!"
                      : "Your order <b style=\"color:#111827;\">#" + orderNumber + "</b> has been delivered. We hope you love your purchase!")
                + "</p>"
                + layout.buildDivider()
                + layout.buildButton(layout.baseUrl() + "/individual/orders",
                        tr ? "Yorum Yap" : "Leave a Review", "#f59e0b")
                + layout.buildDivider()
                + layout.buildAlert(tr ? "Siparişinizle ilgili herhangi bir sorun yaşarsanız lütfen destek ekibimizle iletişime geçin."
                               : "If you have any issues with your order, please contact our support team.",
                "#eff6ff", "#3b82f6", "#1e40af");

        String subject = tr ? "Siparişiniz Teslim Edildi #" + orderNumber + " - Vendora"
                            : "Order Delivered #" + orderNumber + " - Vendora";
        layout.send(toEmail, subject, layout.buildBase(content, lang));
    }

    // ─── STORE EMAILS ─────────────────────────────────────────────────────────

    @Override
    @Async
    public void sendNewOrderNotificationToStore(String storeEmail, String orderNumber,
                                                List<OrderMailItem> items, String lang) {
        boolean tr = MailLayout.isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Yeni Sipariş Alındı! &#128717;" : "New Order Received! &#128717;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "#" + orderNumber + " numaralı yeni bir siparişiniz işlem bekliyor."
                      : "You have a new order <b style=\"color:#111827;\">#" + orderNumber + "</b> waiting to be processed.")
                + "</p>"
                + layout.buildDivider()
                + "<p style=\"color:#374151;font-size:15px;font-weight:600;margin:0 0 12px;\">"
                + (tr ? "Sipariş Ürünleri" : "Order Items") + "</p>"
                + buildOrderItemsTable(items, lang)
                + layout.buildDivider()
                + layout.buildButton(layout.baseUrl() + "/corporate/orders",
                        tr ? "Siparişi İşle" : "Process Order", "#4f46e5");

        String subject = tr ? "Yeni Sipariş #" + orderNumber + " - Vendora"
                            : "New Order #" + orderNumber + " - Vendora";
        layout.send(storeEmail, subject, layout.buildBase(content, lang));
    }
}
