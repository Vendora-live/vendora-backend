package com.vendora.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * The shared look of every Vendora mail and the single way to send an account mail. Tables and inline styles only,
 * images with a fixed size and a text: mail programs drop most CSS and may hide pictures. No SVG, no WebP.
 */
@Component
public class MailLayout {

    public static final String INK = "#1b1f27";
    public static final String MUTED = "#5d6270";
    public static final String LINE = "#e6e8ec";
    private static final String TEAL = "#0F766E";
    public static final String FONT = "font-family:'Segoe UI',Roboto,Helvetica,Arial,sans-serif;";
    public static final String TABLE = "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\">";
    private static final String LINK = "color:" + TEAL + ";font-weight:600;text-decoration:none;";

    private final EmailSender emailSender;
    private final String baseUrl;
    private final String backendUrl;
    private final String instagramUrl;
    private final String contactAddress;

    /** An empty Instagram or contact address simply does not show up in the footer. */
    public MailLayout(EmailSender emailSender,
                      @Value("${app.mail.base-url}") String baseUrl,
                      @Value("${app.backend.base-url}") String backendUrl,
                      @Value("${app.mail.instagram-url:}") String instagramUrl,
                      @Value("${app.mail.contact-address:}") String contactAddress) {
        this.emailSender = emailSender;
        this.baseUrl = baseUrl;
        this.backendUrl = backendUrl;
        this.instagramUrl = instagramUrl;
        this.contactAddress = contactAddress;
    }

    /** Of the web shop. */
    public String baseUrl() {
        return baseUrl;
    }

    public static boolean isTr(String lang) {
        return "tr".equalsIgnoreCase(lang);
    }

    /** For every value that comes from a user or another company. */
    public static String escape(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }

    /** Title and intro, then the sections one below the other; an empty section leaves no gap. */
    public String page(String lang, String title, String intro, String... sections) {
        boolean tr = isTr(lang);
        return "<!DOCTYPE html><html lang=\"" + (tr ? "tr" : "en") + "\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>@media only screen and (max-width:620px){"
                + ".p{padding-left:20px !important;padding-right:20px !important;}"
                + ".o{padding:0 !important;}.c{border-radius:0 !important;}}</style></head>"
                + "<body style=\"margin:0;padding:0;background:#f4f6f8;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" bgcolor=\"#f4f6f8\">"
                + "<tr><td align=\"center\" class=\"o\" style=\"padding:32px 12px;\">"
                + "<table role=\"presentation\" class=\"c\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" bgcolor=\"#ffffff\""
                + " style=\"width:100%;max-width:600px;background:#ffffff;border-radius:14px;\">\n"
                + "<tr><td class=\"p\" align=\"center\" style=\"padding:28px 40px 0;\"><a href=\"" + baseUrl + "\">"
                + "<img src=\"" + backendUrl + "/logo.png\" width=\"44\" height=\"44\" alt=\"Vendora\" style=\"display:block;border:0;\">"
                + "</a></td></tr>\n"
                + "<tr><td class=\"p\" align=\"center\" style=\"padding:24px 40px 0;" + FONT + "\">"
                + "<h1 style=\"margin:0;font-size:24px;line-height:31px;font-weight:700;color:" + INK + ";\">" + title + "</h1>"
                + "<p style=\"margin:10px 0 0;font-size:15px;line-height:24px;color:" + MUTED + ";\">" + intro + "</p></td></tr>\n"
                + Arrays.stream(sections).filter(s -> !s.isEmpty()).collect(Collectors.joining("\n"))
                + "\n" + footer(tr)
                + "\n</table></td></tr></table></body></html>";
    }

    private String footer(boolean tr) {
        String instagram = instagramUrl.isBlank() ? "" : "<a href=\"" + instagramUrl + "\">"
                + "<img src=\"" + backendUrl + "/instagram.png\" width=\"36\" height=\"36\" alt=\"Instagram\""
                + " style=\"display:block;border:0;margin:0 auto 14px;\"></a>";
        String contact = contactAddress.isBlank() ? "" : (tr ? "Sorunuz mu var? " : "Any questions? ")
                + "<a href=\"mailto:" + contactAddress + "\" style=\"" + LINK + "\">" + contactAddress + "</a><br><br>";
        return "<tr><td class=\"p\" style=\"padding:32px 40px 28px;\">" + TABLE
                + "<tr><td align=\"center\" style=\"border-top:1px solid " + LINE + ";padding-top:22px;" + FONT
                + "font-size:13px;line-height:21px;color:" + MUTED + ";\">" + instagram + contact
                + (tr ? "Bu e-posta otomatik gönderildi, lütfen yanıtlamayın." : "This email was sent automatically, please do not reply.")
                + "<br>&#169; 2026 Vendora</td></tr></table></td></tr>";
    }

    // ─── sections of a page ───────────────────────────────────────────────────

    public String button(String url, String text) {
        return "<tr><td class=\"p\" style=\"padding:24px 40px 4px;\">" + TABLE
                + "<tr><td align=\"center\" bgcolor=\"" + TEAL + "\" style=\"border-radius:10px;\">"
                + "<a href=\"" + url + "\" style=\"display:block;padding:15px 20px;" + FONT
                + "font-size:16px;font-weight:700;color:#ffffff;text-decoration:none;\">" + text + "</a></td></tr></table></td></tr>";
    }

    public String section(String title, String body) {
        return "<tr><td class=\"p\" style=\"padding:28px 40px 0;" + FONT + "\">"
                + "<div style=\"font-size:16px;font-weight:700;color:" + INK + ";padding-bottom:4px;\">" + title + "</div>"
                + body + "</td></tr>";
    }

    public String note(String text) {
        return "<tr><td class=\"p\" style=\"padding:24px 40px 0;" + FONT + "\">" + text(text) + "</td></tr>";
    }

    // ─── bodies of a section ──────────────────────────────────────────────────

    public String text(String text) {
        return "<div style=\"font-size:14px;line-height:22px;color:" + MUTED + ";padding-top:4px;\">" + text + "</div>";
    }

    public String row(String label, String value) {
        String cell = FONT + "padding:6px 0;font-size:14px;";
        return "<tr><td style=\"" + cell + "color:" + MUTED + ";\">" + label + "</td>"
                + "<td align=\"right\" style=\"" + cell + "font-weight:600;color:" + INK + ";\">" + value + "</td></tr>";
    }

    public String link(String url) {
        return "<a href=\"" + url + "\" style=\"" + LINK + "word-break:break-all;\">" + url + "</a>";
    }

    /**
     * The full address of a stored product image, same rules as the web shop's {@code getImageUrl}: files of ours come
     * from the backend, the category pictures of old rows are packed in the web app. Null when there is none.
     */
    public String imageUrl(String stored) {
        if (stored == null || stored.isBlank()) return null;
        if (stored.startsWith("http://") || stored.startsWith("https://")) return stored;
        if (stored.startsWith("/uploads/")) return backendUrl + stored;
        if (stored.startsWith("assets/")) return baseUrl + "/" + stored;
        if (!stored.contains("/")) return backendUrl + "/uploads/" + stored;
        return baseUrl + "/assets/images/" + stored;
    }

    public void send(String to, String subject, String html) {
        emailSender.send(to, subject, html);
    }
}
