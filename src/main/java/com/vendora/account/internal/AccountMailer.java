package com.vendora.account.internal;

import com.vendora.mail.MailLayout;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Sends the account mails (verification, password reset, welcome) on a mail thread. */
@Component
@RequiredArgsConstructor
public class AccountMailer {

    private final MailLayout layout;

    @Async
    public void sendVerificationEmail(String toEmail, String token, String lang) {
        boolean tr = MailLayout.isTr(lang);
        String link = layout.baseUrl() + "/verify-email?token=" + token;

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "E-posta Adresinizi Doğrulayın" : "Verify Your Email Address") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0 0 4px;\">"
                + (tr ? "Hoş geldiniz! Neredeyse tamam. E-postanızı doğrulamak ve hesabınızı etkinleştirmek için aşağıdaki butona tıklayın."
                      : "Welcome! You're almost there. Click the button below to verify your email and activate your account.")
                + "</p>"
                + layout.buildDivider()
                + layout.buildButton(link, tr ? "Hesabımı Doğrula" : "Verify My Account", "#4f46e5")
                + layout.buildDivider()
                + layout.buildAlert((tr ? "Buton çalışmazsa bu bağlantıyı tarayıcınıza kopyalayıp yapıştırın:<br>"
                                 : "If the button doesn't work, copy and paste this link into your browser:<br>")
                        + "<a href=\"" + link + "\" style=\"color:#4f46e5;word-break:break-all;\">" + link + "</a>",
                "#f5f3ff", "#4f46e5", "#374151")
                + "<p style=\"color:#9ca3af;font-size:13px;margin:16px 0 0;\">"
                + (tr ? "Bu bağlantı <b>24 saat</b> içinde sona erecektir. Hesap oluşturmadıysanız bu e-postayı görmezden gelebilirsiniz."
                      : "This link expires in <b>24 hours</b>. If you didn't create an account, you can safely ignore this email.")
                + "</p>";

        String subject = tr ? "Vendora hesabını doğrula" : "Verify your Vendora account";
        layout.send(toEmail, subject, layout.buildBase(content, lang));
    }

    @Async
    public void sendPasswordResetEmail(String toEmail, String token, String lang) {
        boolean tr = MailLayout.isTr(lang);
        String link = layout.baseUrl() + "/reset-password?token=" + token;

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Şifrenizi Sıfırlayın" : "Reset Your Password") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Şifrenizi sıfırlama talebinizi aldık. Yeni bir şifre belirlemek için aşağıdaki butona tıklayın."
                      : "We received a request to reset your password. Click the button below to set a new one.")
                + "</p>"
                + layout.buildDivider()
                + layout.buildButton(link, tr ? "Şifremi Sıfırla" : "Reset My Password", "#dc2626")
                + layout.buildDivider()
                + layout.buildAlert((tr ? "&#9888; Güvenliğiniz için bu bağlantıyı kimseyle paylaşmayın."
                                 : "&#9888; For your security, never share this link with anyone."),
                "#fff7ed", "#f97316", "#92400e")
                + "<p style=\"color:#9ca3af;font-size:13px;margin:16px 0 0;\">"
                + (tr ? "Bu bağlantı <b>15 dakika</b> içinde sona erecektir. Şifre sıfırlama talebinde bulunmadıysanız bu e-postayı görmezden gelebilirsiniz."
                      : "This link expires in <b>15 minutes</b>. If you didn't request a password reset, please ignore this email.")
                + "</p>";

        String subject = tr ? "Şifre Sıfırlama Talebi - Vendora" : "Password Reset Request - Vendora";
        layout.send(toEmail, subject, layout.buildBase(content, lang));
    }

    @Async
    public void sendWelcomeEmail(String toEmail, String lang) {
        boolean tr = MailLayout.isTr(lang);

        String content = "<h2 style=\"color:#111827;margin:0 0 8px;font-size:22px;\">"
                + (tr ? "Vendora'ya Hoş Geldiniz! &#127881;" : "Welcome to Vendora! &#127881;") + "</h2>"
                + "<p style=\"color:#6b7280;font-size:15px;line-height:1.7;margin:0;\">"
                + (tr ? "Hesabınız hazır. Onaylı mağazalardan binlerce ürünü keşfetmeye başlayın."
                      : "Your account is ready. Start exploring thousands of products from verified stores.")
                + "</p>"
                + layout.buildDivider()
                + layout.buildButton(layout.baseUrl() + "/individual/products",
                        tr ? "Alışverişe Başla" : "Start Shopping", "#4f46e5")
                + layout.buildDivider()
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
        layout.send(toEmail, subject, layout.buildBase(content, lang));
    }
}
