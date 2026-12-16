package com.vendora.mail;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The shared look of every Vendora mail (page frame, buttons, tables) and the single way to send one. */
@Component
@RequiredArgsConstructor
public class MailLayout {

    @Value("${app.mail.base-url}")
    private String baseUrl;

    private final EmailSender emailSender;

    public String baseUrl() {
        return baseUrl;
    }

    public static boolean isTr(String lang) {
        return "tr".equalsIgnoreCase(lang);
    }

    public String buildBase(String content, String lang) {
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

    public String buildButton(String url, String text, String color) {
        return "<div style=\"text-align:center;margin:28px 0;\">"
                + "<a href=\"" + url + "\" class=\"btn\" style=\"background:" + color + ";\">"
                + text + "</a>"
                + "</div>";
    }

    public String buildDivider() {
        return "<hr class=\"divider\" />";
    }

    public String buildAlert(String text, String bgColor, String borderColor, String textColor) {
        return "<div class=\"alert\" style=\"background:" + bgColor + ";border-left:4px solid "
                + borderColor + ";color:" + textColor + ";\">"
                + text
                + "</div>";
    }

    public String buildInfoTable(String... rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("<table class=\"info-table\">");
        for (String row : rows) sb.append(row);
        sb.append("</table>");
        return sb.toString();
    }

    public String buildInfoRow(String label, String value) {
        return "<tr>"
                + "<td style=\"color:#6b7280;font-weight:500;width:40%;\">" + label + "</td>"
                + "<td style=\"color:#111827;font-weight:600;text-align:right;\">" + value + "</td>"
                + "</tr>";
    }

    public void send(String to, String subject, String html) {
        emailSender.send(to, subject, html);
    }
}
