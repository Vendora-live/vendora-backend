package com.vendora.notification.internal;

import com.vendora.mail.MailLayout;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import static com.vendora.mail.MailLayout.FONT;
import static com.vendora.mail.MailLayout.INK;
import static com.vendora.mail.MailLayout.LINE;
import static com.vendora.mail.MailLayout.MUTED;
import static com.vendora.mail.MailLayout.TABLE;
import static com.vendora.mail.MailLayout.escape;

/** Template Method: every order mail is title + intro, one button, then the details. Subclasses fill the parts. */
abstract class MailTemplate {

    private static final int LONGEST_NAME = 80;

    record Rendered(String subject, String html) {
    }

    protected final MailLayout layout;

    protected MailTemplate(MailLayout layout) {
        this.layout = layout;
    }

    final Rendered render(String lang) {
        boolean tr = MailLayout.isTr(lang);
        return new Rendered(subject(tr), layout.page(lang, title(tr), intro(tr), button(tr), details(tr)));
    }

    protected abstract String subject(boolean tr);

    protected abstract String title(boolean tr);

    protected abstract String intro(boolean tr);

    protected abstract String button(boolean tr);

    /** Sections of {@link MailLayout}, may be empty. */
    protected String details(boolean tr) {
        return "";
    }

    // ─── building blocks ──────────────────────────────────────────────────────

    /** Amount in the mail's language, independent of the server locale: tr "1.039,98 TL", en "1,039.98 TL". */
    protected static String money(BigDecimal amount, boolean tr) {
        return String.format(tr ? Locale.forLanguageTag("tr") : Locale.ENGLISH, "%,.2f TL", amount);
    }

    protected static String bold(String text) {
        return "<b style=\"color:" + INK + ";\">" + text + "</b>";
    }

    protected String orderButton(String orderNumber, boolean tr) {
        return layout.button(layout.baseUrl() + "/individual/orders/" + orderNumber, tr ? "Siparişimi gör" : "View my order");
    }

    protected String address(MailAddress address, boolean tr) {
        return layout.section(tr ? "Teslimat adresi" : "Delivery address", layout.text(
                (address.name().isEmpty() ? "" : escape(address.name()) + "<br>")
                        + escape(address.district()) + " / " + escape(address.city())));
    }

    /** One card per line; a click opens the product. */
    protected String cards(String title, List<OrderMailItem> items, boolean tr) {
        return cards(title, items, item -> "/individual/products/" + item.productId(), tr);
    }

    protected String cards(String title, List<OrderMailItem> items, Function<OrderMailItem, String> page, boolean tr) {
        StringBuilder cards = new StringBuilder(TABLE);
        for (int i = 0; i < items.size(); i++) {
            cards.append(card(items.get(i), layout.baseUrl() + page.apply(items.get(i)), i == items.size() - 1, tr));
        }
        return layout.section(title, cards.append("</table>").toString());
    }

    private String card(OrderMailItem item, String url, boolean last, boolean tr) {
        String name = escape(shorten(item.productName()));
        String line = last ? "" : "border-bottom:1px solid " + LINE + ";";
        String imageUrl = layout.imageUrl(item.imageUrl());
        String image = imageUrl == null
                ? "<div style=\"width:88px;height:88px;border-radius:10px;background:#f1f3f5;\"></div>"
                : "<a href=\"" + url + "\"><img src=\"" + escape(imageUrl) + "\" width=\"88\" height=\"88\" alt=\"" + name
                        + "\" style=\"display:block;border:0;border-radius:10px;object-fit:cover;background:#f1f3f5;font-size:12px;color:"
                        + MUTED + ";\"></a>";
        BigDecimal subtotal = item.unitPrice().multiply(BigDecimal.valueOf(item.quantity()));
        return "<tr><td width=\"88\" valign=\"top\" style=\"padding:16px 0;" + line + "\">" + image + "</td>"
                + "<td valign=\"top\" style=\"padding:16px 0 16px 16px;" + line + FONT + "\">"
                + "<div style=\"font-size:13px;line-height:18px;color:" + MUTED + ";\">" + escape(item.storeName()) + "</div>"
                + "<a href=\"" + url + "\" style=\"display:block;margin:2px 0 6px;font-size:15px;line-height:21px;font-weight:600;color:"
                + INK + ";text-decoration:none;\">" + name + "</a>"
                + TABLE + "<tr><td style=\"" + FONT + "font-size:14px;color:" + MUTED + ";\">" + (tr ? "Adet: " : "Qty: ") + item.quantity() + "</td>"
                + "<td align=\"right\" style=\"" + FONT + "font-size:15px;font-weight:700;color:" + INK + ";\">" + money(subtotal, tr)
                + "</td></tr></table></td></tr>";
    }

    private static String shorten(String name) {
        return name.length() <= LONGEST_NAME ? name : name.substring(0, LONGEST_NAME - 1).stripTrailing() + "…";
    }
}
