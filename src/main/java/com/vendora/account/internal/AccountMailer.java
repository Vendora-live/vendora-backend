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
        String html = layout.page(lang,
                tr ? "E-posta adresinizi doğrulayın" : "Verify your email address",
                tr ? "Hoş geldiniz! Hesabınızı etkinleştirmek için aşağıdaki butona basın."
                   : "Welcome! Click the button below to activate your account.",
                layout.button(link, tr ? "Hesabımı doğrula" : "Verify my account"),
                layout.note((tr ? "Buton çalışmazsa bu bağlantıyı tarayıcınıza yapıştırın:<br>"
                                : "If the button doesn't work, paste this link into your browser:<br>") + layout.link(link)),
                layout.note(tr ? "Bağlantı <b>24 saat</b> geçerlidir. Hesap oluşturmadıysanız bu e-postayı görmezden gelebilirsiniz."
                               : "The link works for <b>24 hours</b>. If you didn't create an account, you can ignore this email."));
        layout.send(toEmail, tr ? "Vendora hesabını doğrula" : "Verify your Vendora account", html);
    }

    @Async
    public void sendPasswordResetEmail(String toEmail, String token, String lang) {
        boolean tr = MailLayout.isTr(lang);
        String link = layout.baseUrl() + "/reset-password?token=" + token;
        String html = layout.page(lang,
                tr ? "Şifrenizi sıfırlayın" : "Reset your password",
                tr ? "Şifrenizi sıfırlama talebinizi aldık. Yeni bir şifre belirlemek için aşağıdaki butona basın."
                   : "We received a request to reset your password. Click the button below to set a new one.",
                layout.button(link, tr ? "Şifremi sıfırla" : "Reset my password"),
                layout.note(tr ? "Güvenliğiniz için bu bağlantıyı kimseyle paylaşmayın. Bağlantı <b>15 dakika</b> geçerlidir. "
                                + "Bu talebi siz yapmadıysanız bu e-postayı görmezden gelebilirsiniz."
                               : "For your security, never share this link with anyone. It works for <b>15 minutes</b>. "
                                + "If you didn't ask for this, you can ignore this email."));
        layout.send(toEmail, tr ? "Şifre Sıfırlama Talebi - Vendora" : "Password Reset Request - Vendora", html);
    }

    @Async
    public void sendWelcomeEmail(String toEmail, String lang) {
        boolean tr = MailLayout.isTr(lang);
        String html = layout.page(lang,
                tr ? "Vendora'ya hoş geldiniz" : "Welcome to Vendora",
                tr ? "Hesabınız hazır. Onaylı mağazalardan binlerce ürünü keşfetmeye başlayın."
                   : "Your account is ready. Start exploring thousands of products from verified stores.",
                layout.button(layout.baseUrl() + "/individual/products", tr ? "Alışverişe başla" : "Start shopping"));
        layout.send(toEmail, tr ? "Vendora'ya Hoş Geldiniz!" : "Welcome to Vendora!", html);
    }
}
