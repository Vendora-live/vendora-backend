package com.vendora.services.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vendora.entities.OrderItem;
import com.vendora.services.IEmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements IEmailService {

    @Value("${app.mail.from}")
    private String fromEmail;

    @Value("${app.mail.base-url}")
    private String baseUrl;

    @Value("${app.resend.api-key}")
    private String mailApiKey;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private boolean isTr(String lang) {
        return "tr".equalsIgnoreCase(lang);
    }

    // ─── CORE HTML BUILDERS ───────────────────────────────────────────────────

    private String buildBase(String content, String lang) {
        boolean tr = isTr(lang);
        String logoHtml = "<a href=\"" + baseUrl + "\">"
                + "<img src=\"https://api.vendora.live/logo.png\" alt=\"Vendora\" style=\"height:48px;width:auto;\" />"
                + "</a>";

        String footerLine1 = tr
                ? "Bu e-posta otomatik olarak gönderilmiştir. Lütfen yanıtlamayın."
                : "This email was sent automatically. Please do not reply.";
        String footerLine2 = tr
                ? "&#169; 2026 Vendora. Tüm hakları saklıdır."
                : "&#169; 2026 Vendora. All rights reserved.";

        return "<!DOCTYPE html>"
                + "<html lang=\"" + (tr ? "tr" : "en") + "\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\">"
                + "<style>"
                + "body{margin:0;padding:0;background:#f4f6f9;font-family:'Segoe UI',Tahoma,Arial,sans-serif;}"
                + "table{border-collapse:collapse;mso-table-lspace:0;mso-table-rspace:0;}"
                + ".wrapper{width:100%;background:#f4f6f9;padding:32px 0;}"
                + ".container{width:600px;max-width:100%;margin:0 auto;background:#ffffff;"
                + "border-radius:16px;overflow:hidden;box-shadow:0 2px 20px rgba(0,0,0,0.08);}"
                + ".header{background:#ffffff;padding:24px 40px;text-align:center;border-bottom:2px solid #f0f0f0;}"
                + ".body-content{padding:40px;color:#374151;}"
                + ".footer-content{background:#f9fafb;padding:24px 40px;text-align:center;border-top:1px solid #eef0f3;}"
                + ".divider{height:1px;background:#eef0f3;margin:28px 0;border:none;}"
                + ".btn{display:inline-block;padding:14px 32px;border-radius:8px;font-weight:700;"
                + "font-size:15px;text-decoration:none;letter-spacing:0.3px;"
                + "box-shadow:0 2px 8px rgba(0,0,0,0.12);color:#ffffff !important;}"
                + ".alert{padding:14px 18px;border-radius:8px;margin:20px 0;font-size:14px;line-height:1.6;}"
                + ".info-table{width:100%;border-collapse:collapse;margin:20px 0;"
                + "border:1px solid #eef0f3;border-radius:8px;overflow:hidden;}"
                + ".info-table td{padding:12px 16px;font-size:14px;border-bottom:1px solid #eef0f3;}"
                + ".info-table tr:last-child td{border-bottom:none;}"
                + ".items-table{width:100%;border-collapse:collapse;margin:20px 0;border:1px solid #eef0f3;}"
                + ".items-table th{padding:12px 16px;background:#f9fafb;font-size:13px;"
                + "color:#6b7280;font-weight:600;border-bottom:1px solid #eef0f3;}"
                + ".items-table td{padding:12px 16px;font-size:14px;color:#374151;border-bottom:1px solid #f3f4f6;}"
                + ".items-table tr:last-child td{border-bottom:none;}"
                + ".items-table tr:nth-child(even) td{background:#fafbfc;}"
                + "@media only screen and (max-width:620px){"
                + ".container{width:100% !important;border-radius:0 !important;}"
                + ".body-content{padding:24px 16px !important;}"
                + ".header{padding:20px 16px !important;}"
                + ".footer-content{padding:20px 16px !important;}"
                + ".btn{display:block !important;text-align:center !important;}"
                + ".info-table td,.items-table th,.items-table td{padding:10px 12px !important;}"
                + "}"
                + "</style></head>"
                + "<body><div class=\"wrapper\">"
                + "<table class=\"container\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" align=\"center\">"
                + "<tr><td class=\"header\">" + logoHtml + "</td></tr>"
                + "<tr><td class=\"body-content\">" + content + "</td></tr>"
                + "<tr><td class=\"footer-content\">"
                + "<p style=\"color:#9ca3af;font-size:12px;margin:0 0 4px;\">" + footerLine1 + "</p>"
                + "<p style=\"color:#d1d5db;font-size:11px;margin:0;\">" + footerLine2 + "</p>"
                + "</td></tr>"
                + "</table>"
                + "</div></body></html>";
    }

    private String buildButton(String url, String text, String color) {
        return "<div style=\"text-align:center;margin:28px 0;\">"
                + "<a href=\"" + url + "\" class=\"btn\" style=\"background:" + color + ";\">"
                + text + "</a>"
                + "</div>";
    }

    private String buildDivider() {
        return "<hr class=\"divider\" />";
    }

    private String buildAlert(String text, String bgColor, String borderColor, String textColor) {
        return "<div class=\"alert\" style=\"background:" + bgColor + ";border-left:4px solid "
                + borderColor + ";color:" + textColor + ";\">"
                + text
                + "</div>";
    }

    private String buildInfoTable(String... rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("<table class=\"info-table\">");
        for (String row : rows) sb.append(row);
        sb.append("</table>");
        return sb.toString();
    }

    private String buildInfoRow(String label, String value) {
        return "<tr>"
                + "<td style=\"color:#6b7280;font-weight:500;width:40%;\">" + label + "</td>"
                + "<td style=\"color:#111827;font-weight:600;text-align:right;\">" + value + "</td>"
                + "</tr>";
    }

    private String buildOrderItemsTable(List<OrderItem> items, String lang) {
        boolean tr = isTr(lang);
        StringBuilder sb = new StringBuilder();
        sb.append("<table class=\"items-table\">")
                .append("<tr>")
                .append("<th style=\"text-align:left;\">").append(tr ? "Ürün" : "Product").append("</th>")
                .append("<th style=\"text-align:center;\">").append(tr ? "Adet" : "Qty").append("</th>")
                .append("<th style=\"text-align:right;\">").append(tr ? "Fiyat" : "Price").append("</th>")
                .append("</tr>");

        for (OrderItem item : items) {
            BigDecimal subtotal = item.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            sb.append("<tr>")
                    .append("<td>").append(item.getProduct().getName()).append("</td>")
                    .append("<td style=\"text-align:center;\">").append(item.getQuantity()).append("</td>")
                    .append("<td style=\"text-align:right;\">").append(String.format("%.2f TL", subtotal)).append("</td>")
                    .append("</tr>");
        }

        sb.append("</table>");
        return sb.toString();
    }

    // ─── EMAIL SENDER ─────────────────────────────────────────────────────────

    private void send(String to, String subject, String html) {
        try {
            String url = "https://api.resend.com/emails";

            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + mailApiKey);
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> bodyMap = new HashMap<>();
            bodyMap.put("from", fromEmail);
            bodyMap.put("to", List.of(to));
            bodyMap.put("subject", subject);
            bodyMap.put("html", html);

            String body = objectMapper.writeValueAsString(bodyMap);

            HttpEntity<String> entity = new HttpEntity<>(body, headers);
            restTemplate.postForEntity(url, entity, String.class);

        } catch (Exception e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage(), e);
            throw new RuntimeException("Failed to send email to: " + to, e);
        }
    }

    // ─── AUTH EMAILS ──────────────────────────────────────────────────────────

    @Override
    @Async
    public void sendVerificationEmail(String toEmail, String token, String lang) {
        boolean tr = isTr(lang);
        String link = baseUrl + "/verify-email?token=" + token;

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "E-posta Adresinizi Doğrulayın" : "Verify Your Email Address") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0 0 4px;\">"
                + (tr ? "Hoş geldiniz! Neredeyse tamam. E-postanızı doğrulamak ve hesabınızı etkinleştirmek için aşağıdaki butona tıklayın."
                      : "Welcome! You're almost there. Click the button below to verify your email and activate your account.")
                + "</p>"
                + buildDivider()
                + buildButton(link, tr ? "Hesabımı Doğrula" : "Verify My Account", "#4f46e5")
                + buildDivider()
                + buildAlert((tr ? "Buton çalışmazsa bu bağlantıyı tarayıcınıza kopyalayıp yapıştırın:<br>"
                                 : "If the button doesn't work, copy and paste this link into your browser:<br>")
                        + "<a href=\"" + link + "\" style=\"color:#4f46e5;word-break:break-all;\">" + link + "</a>",
                "#f5f3ff", "#4f46e5", "#374151")
                + "<p style=\"color:#9ca3af;font-size:13px;margin:16px 0 0;\">"
                + (tr ? "Bu bağlantı <b>24 saat</b> içinde sona erecektir. Hesap oluşturmadıysanız bu e-postayı görmezden gelebilirsiniz."
                      : "This link expires in <b>24 hours</b>. If you didn't create an account, you can safely ignore this email.")
                + "</p>";

        String subject = tr ? "Vendora hesabını doğrula" : "Verify your Vendora account";
        send(toEmail, subject, buildBase(content, lang));
    }

    @Override
    @Async
    public void sendPasswordResetEmail(String toEmail, String token, String lang) {
        boolean tr = isTr(lang);
        String link = baseUrl + "/reset-password?token=" + token;

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Şifrenizi Sıfırlayın" : "Reset Your Password") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Şifrenizi sıfırlama talebinizi aldık. Yeni bir şifre belirlemek için aşağıdaki butona tıklayın."
                      : "We received a request to reset your password. Click the button below to set a new one.")
                + "</p>"
                + buildDivider()
                + buildButton(link, tr ? "Şifremi Sıfırla" : "Reset My Password", "#dc2626")
                + buildDivider()
                + buildAlert((tr ? "&#9888; Güvenliğiniz için bu bağlantıyı kimseyle paylaşmayın."
                                 : "&#9888; For your security, never share this link with anyone."),
                "#fff7ed", "#f97316", "#92400e")
                + "<p style=\"color:#9ca3af;font-size:13px;margin:16px 0 0;\">"
                + (tr ? "Bu bağlantı <b>15 dakika</b> içinde sona erecektir. Şifre sıfırlama talebinde bulunmadıysanız bu e-postayı görmezden gelebilirsiniz."
                      : "This link expires in <b>15 minutes</b>. If you didn't request a password reset, please ignore this email.")
                + "</p>";

        String subject = tr ? "Şifre Sıfırlama Talebi - Vendora" : "Password Reset Request - Vendora";
        send(toEmail, subject, buildBase(content, lang));
    }

    @Override
    @Async
    public void sendWelcomeEmail(String toEmail, String lang) {
        boolean tr = isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Vendora'ya Hoş Geldiniz! &#127881;" : "Welcome to Vendora! &#127881;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Hesabınız hazır. Onaylı mağazalardan binlerce ürünü keşfetmeye başlayın."
                      : "Your account is ready. Start exploring thousands of products from verified stores.")
                + "</p>"
                + buildDivider()
                + buildButton(baseUrl + "/individual/products",
                        tr ? "Alışverişe Başla" : "Start Shopping", "#4f46e5")
                + buildDivider()
                + "<table width=\"100%\" cellpadding=\"0\" cellspacing=\"0\">"
                + "<tr>"
                + "<td width=\"33%\" style=\"text-align:center;padding:16px 8px;\">"
                + "<div style=\"font-size:32px;margin-bottom:8px;\">&#128717;</div>"
                + "<p style=\"color:#374151;font-size:13px;font-weight:600;margin:0;\">" + (tr ? "Ürünleri Keşfet" : "Browse Products") + "</p>"
                + "<p style=\"color:#9ca3af;font-size:12px;margin:4px 0 0;\">" + (tr ? "Binlerce ürün" : "Thousands of items") + "</p>"
                + "</td>"
                + "<td width=\"33%\" style=\"text-align:center;padding:16px 8px;\">"
                + "<div style=\"font-size:32px;margin-bottom:8px;\">&#127978;</div>"
                + "<p style=\"color:#374151;font-size:13px;font-weight:600;margin:0;\">" + (tr ? "Mağazaları Keşfet" : "Discover Stores") + "</p>"
                + "<p style=\"color:#9ca3af;font-size:12px;margin:4px 0 0;\">" + (tr ? "Onaylı satıcılar" : "Verified sellers") + "</p>"
                + "</td>"
                + "<td width=\"33%\" style=\"text-align:center;padding:16px 8px;\">"
                + "<div style=\"font-size:32px;margin-bottom:8px;\">&#11088;</div>"
                + "<p style=\"color:#374151;font-size:13px;font-weight:600;margin:0;\">" + (tr ? "Yorum Bırak" : "Leave Reviews") + "</p>"
                + "<p style=\"color:#9ca3af;font-size:12px;margin:4px 0 0;\">" + (tr ? "Deneyimini paylaş" : "Share your experience") + "</p>"
                + "</td>"
                + "</tr>"
                + "</table>";

        String subject = tr ? "Vendora'ya Hoş Geldiniz!" : "Welcome to Vendora!";
        send(toEmail, subject, buildBase(content, lang));
    }

    // ─── ORDER EMAILS ─────────────────────────────────────────────────────────

    @Override
    @Async
    public void sendOrderConfirmationEmail(String toEmail, String orderNumber,
                                           BigDecimal totalAmount, List<OrderItem> items, String lang) {
        boolean tr = isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Siparişiniz Onaylandı! &#9989;" : "Order Confirmed! &#9989;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Satın alımınız için teşekkür ederiz! Siparişiniz alındı ve işleme alınıyor."
                      : "Thank you for your purchase! Your order has been received and is being processed.")
                + "</p>"
                + buildDivider()
                + "<p style=\"color:#374151;font-size:15px;font-weight:600;margin:0 0 12px;\">"
                + (tr ? "Sipariş Özeti" : "Order Summary") + "</p>"
                + buildOrderItemsTable(items, lang)
                + buildDivider()
                + buildInfoTable(
                        buildInfoRow(tr ? "Sipariş Numarası" : "Order Number", "#" + orderNumber),
                        buildInfoRow(tr ? "Toplam Tutar" : "Total Amount", String.format("%.2f TL", totalAmount)))
                + buildDivider()
                + buildAlert((tr ? "&#128666; Siparişiniz kargoya verildiğinde takip bilgisiyle birlikte sizi bilgilendireceğiz."
                                 : "&#128666; We will notify you when your order is shipped with tracking information."),
                "#f0fdf4", "#22c55e", "#166534");

        String subject = tr ? "Siparişiniz Onaylandı #" + orderNumber + " - Vendora"
                            : "Order Confirmed #" + orderNumber + " - Vendora";
        send(toEmail, subject, buildBase(content, lang));
    }

    @Override
    @Async
    public void sendOrderCancellationEmail(String toEmail, String orderNumber, String reason, String lang) {
        boolean tr = isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Sipariş İptal Edildi" : "Order Cancelled") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "#" + orderNumber + " numaralı siparişiniz iptal edildi."
                      : "Your order <b style=\"color:#111827;\">#" + orderNumber + "</b> has been cancelled.")
                + "</p>"
                + buildDivider()
                + buildAlert((tr ? "Neden: " : "Reason: ") + reason, "#fef2f2", "#ef4444", "#991b1b")
                + buildAlert(tr ? "Bu sipariş için ödeme yaptıysanız, iade işleminiz 3-5 iş günü içinde gerçekleştirilecektir."
                               : "If you paid for this order, a refund will be processed within 3-5 business days.",
                "#eff6ff", "#3b82f6", "#1e40af");

        String subject = tr ? "Siparişiniz İptal Edildi #" + orderNumber + " - Vendora"
                            : "Order Cancelled #" + orderNumber + " - Vendora";
        send(toEmail, subject, buildBase(content, lang));
    }

    // ─── SHIPMENT EMAILS ──────────────────────────────────────────────────────

    @Override
    @Async
    public void sendShipmentCreatedEmail(String toEmail, String orderNumber,
                                         String trackingNumber, String cargoFirm, String lang) {
        boolean tr = isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Siparişiniz Yolda! &#128666;" : "Your Order is On Its Way! &#128666;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Harika haber! #" + orderNumber + " numaralı siparişiniz kargoya verildi."
                      : "Great news! Your order <b style=\"color:#111827;\">#" + orderNumber + "</b> has been shipped.")
                + "</p>"
                + buildDivider()
                + "<p style=\"color:#374151;font-size:15px;font-weight:600;margin:0 0 12px;\">"
                + (tr ? "Kargo Detayları" : "Shipment Details") + "</p>"
                + buildInfoTable(
                        buildInfoRow(tr ? "Kargo Firması" : "Cargo Firm", cargoFirm),
                        buildInfoRow(tr ? "Takip Numarası" : "Tracking Number",
                                "<span style=\"font-family:monospace;background:#f3f4f6;padding:3px 10px;"
                                        + "border-radius:6px;font-size:14px;color:#111827;\">" + trackingNumber + "</span>"))
                + buildDivider()
                + buildAlert(tr ? "Yukarıdaki takip numarasıyla kargo firmasının web sitesinden gönderinizi takip edebilirsiniz."
                               : "You can track your shipment using the tracking number above on the cargo firm's website.",
                "#f0fdf4", "#22c55e", "#166534");

        String subject = tr ? "Siparişiniz Kargoya Verildi! #" + orderNumber + " - Vendora"
                            : "Your Order Has Shipped! #" + orderNumber + " - Vendora";
        send(toEmail, subject, buildBase(content, lang));
    }

    @Override
    @Async
    public void sendOrderDeliveredEmail(String toEmail, String orderNumber, String lang) {
        boolean tr = isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Siparişiniz Teslim Edildi! &#127881;" : "Order Delivered! &#127881;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "#" + orderNumber + " numaralı siparişiniz teslim edildi. Alışverişinizden memnun kalmanızı umuyoruz!"
                      : "Your order <b style=\"color:#111827;\">#" + orderNumber + "</b> has been delivered. We hope you love your purchase!")
                + "</p>"
                + buildDivider()
                + buildButton(baseUrl + "/individual/orders",
                        tr ? "Yorum Yap" : "Leave a Review", "#f59e0b")
                + buildDivider()
                + buildAlert(tr ? "Siparişinizle ilgili herhangi bir sorun yaşarsanız lütfen destek ekibimizle iletişime geçin."
                               : "If you have any issues with your order, please contact our support team.",
                "#eff6ff", "#3b82f6", "#1e40af");

        String subject = tr ? "Siparişiniz Teslim Edildi #" + orderNumber + " - Vendora"
                            : "Order Delivered #" + orderNumber + " - Vendora";
        send(toEmail, subject, buildBase(content, lang));
    }

    // ─── STORE EMAILS ─────────────────────────────────────────────────────────

    @Override
    @Async
    public void sendNewOrderNotificationToStore(String storeEmail, String orderNumber,
                                                List<OrderItem> items, String lang) {
        boolean tr = isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Yeni Sipariş Alındı! &#128717;" : "New Order Received! &#128717;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "#" + orderNumber + " numaralı yeni bir siparişiniz işlem bekliyor."
                      : "You have a new order <b style=\"color:#111827;\">#" + orderNumber + "</b> waiting to be processed.")
                + "</p>"
                + buildDivider()
                + "<p style=\"color:#374151;font-size:15px;font-weight:600;margin:0 0 12px;\">"
                + (tr ? "Sipariş Ürünleri" : "Order Items") + "</p>"
                + buildOrderItemsTable(items, lang)
                + buildDivider()
                + buildButton(baseUrl + "/corporate/orders",
                        tr ? "Siparişi İşle" : "Process Order", "#4f46e5");

        String subject = tr ? "Yeni Sipariş #" + orderNumber + " - Vendora"
                            : "New Order #" + orderNumber + " - Vendora";
        send(storeEmail, subject, buildBase(content, lang));
    }
}
