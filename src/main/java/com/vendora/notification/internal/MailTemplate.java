package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;
import org.springframework.web.util.HtmlUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Template Method: every order mail is title + intro, then details, button and closing note with a divider
 * between them. Subclasses fill the parts; an empty part disappears together with its divider.
 */
abstract class MailTemplate {

    record Rendered(String subject, String html) {
    }

    protected final MailLayout layout;

    protected MailTemplate(MailLayout layout) {
        this.layout = layout;
    }

    final Rendered render(String lang) {
        boolean tr = MailLayout.isTr(lang);
        String head = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">" + title(tr) + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">" + intro(tr) + "</p>";
        String content = Stream.of(head, details(tr), button(tr), note(tr))
                .filter(part -> !part.isEmpty())
                .collect(Collectors.joining(layout.buildDivider()));
        return new Rendered(subject(tr), layout.buildBase(content, lang));
    }

    protected abstract String subject(boolean tr);

    protected abstract String title(boolean tr);

    protected abstract String intro(boolean tr);

    protected String details(boolean tr) {
        return "";
    }

    protected String button(boolean tr) {
        return "";
    }

    protected String note(boolean tr) {
        return "";
    }

    // ─── building blocks ──────────────────────────────────────────────────────

    /** For every value that comes from a user or another company. */
    protected static String escape(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }

    /** Amount in the mail's language, independent of the server locale: tr "39,98 TL", en "39.98 TL". */
    protected static String money(BigDecimal amount, boolean tr) {
        return String.format(tr ? Locale.forLanguageTag("tr") : Locale.ENGLISH, "%.2f TL", amount);
    }

    protected static String bold(String text) {
        return "<b style=\"color:#111827;\">" + text + "</b>";
    }

    protected static String sectionTitle(String text) {
        return "<p style=\"color:#374151;font-size:15px;font-weight:600;margin:0 0 12px;\">" + text + "</p>";
    }

    protected static String itemsTable(List<OrderMailItem> items, boolean tr) {
        StringBuilder sb = new StringBuilder("<table class=\"items-table\"><tr>")
                .append("<th style=\"text-align:left;\">").append(tr ? "Ürün" : "Product").append("</th>")
                .append("<th style=\"text-align:center;\">").append(tr ? "Adet" : "Qty").append("</th>")
                .append("<th style=\"text-align:right;\">").append(tr ? "Fiyat" : "Price").append("</th>")
                .append("</tr>");
        for (OrderMailItem item : items) {
            BigDecimal subtotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
            sb.append("<tr>")
                    .append("<td>").append(escape(item.productName())).append("</td>")
                    .append("<td style=\"text-align:center;\">").append(item.quantity()).append("</td>")
                    .append("<td style=\"text-align:right;\">").append(money(subtotal, tr)).append("</td>")
                    .append("</tr>");
        }
        return sb.append("</table>").toString();
    }

    protected String greenNote(String text) {
        return layout.buildAlert(text, "#f0fdf4", "#22c55e", "#166534");
    }

    protected String blueNote(String text) {
        return layout.buildAlert(text, "#eff6ff", "#3b82f6", "#1e40af");
    }
}
