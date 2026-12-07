package com.vendora.services;


import com.vendora.mail.OrderMailItem;

import java.math.BigDecimal;
import java.util.List;

public interface IEmailService {

    // --- AUTH ---
    void sendVerificationEmail(String toEmail, String token, String lang);
    void sendPasswordResetEmail(String toEmail, String token, String lang);
    void sendWelcomeEmail(String toEmail, String lang);

    // --- Order ---
    void sendOrderConfirmationEmail(String toEmail, String orderNumber, BigDecimal totalAmount, List<OrderMailItem> items, String lang);
    void sendOrderCancellationEmail(String toEmail, String orderNumber, String reason, String lang);

    // --- Shipment ---
    void sendShipmentCreatedEmail(String toEmail, String orderNumber, String trackingNumber, String cargoFirm, String lang);
    void sendOrderDeliveredEmail(String toEmail, String orderNumber, String lang);

    // --- Store ---
    void sendNewOrderNotificationToStore(String storeEmail, String orderNumber, List<OrderMailItem> items, String lang);
}
