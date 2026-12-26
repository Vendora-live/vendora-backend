package com.vendora.notification.internal;

import com.vendora.notification.domain.Notification;

/** What a locked phone shows. Everyone near it can read that, so no amounts and no product names. */
record PushText(String title, String body) {

    static PushText of(Notification n, String language) {
        boolean tr = "tr".equals(language);
        String order = "#" + n.getOrderId();
        return switch (n.getType()) {
            case NEW_ORDER -> tr
                    ? new PushText("Yeni bir siparişiniz var", order + " numaralı sipariş kargolanmayı bekliyor")
                    : new PushText("You have a new order", "Order " + order + " is waiting to be shipped");
            case ORDER_SHIPPED -> tr
                    ? new PushText("Siparişiniz kargoya verildi", order + " numaralı siparişiniz yolda")
                    : new PushText("Your order has been shipped", "Order " + order + " is on its way");
            case ORDER_DELIVERED -> tr
                    ? new PushText("Siparişiniz teslim edildi", order + " numaralı sipariş. Ürünleri nasıl buldunuz?")
                    : new PushText("Your order has been delivered", "Order " + order + ". How do you like the products?");
            case REFUND_APPROVED -> tr
                    ? new PushText("İadeniz onaylandı", order + " numaralı siparişin parası kartınıza geri dönüyor")
                    : new PushText("Your refund has been approved", "The money for order " + order + " is on its way back to your card");
            case REFUND_REJECTED -> tr
                    ? new PushText("İade talebiniz reddedildi", order + " numaralı sipariş. Nedenini iadeler sayfasında görebilirsiniz")
                    : new PushText("Your refund request was rejected", "Order " + order + ". See the reason on the refunds page");
            case EXTRA_PAYMENT_REFUNDED -> tr
                    ? new PushText("Fazla ödemeniz iade ediliyor", order + " numaralı sipariş için ikinci kez alınan ödeme geri gönderildi")
                    : new PushText("Your extra payment is being returned", "A second payment was taken for order " + order + ". It is on its way back to you");
            case FAVORITE_PRICE_DROPPED -> throw new IllegalArgumentException("never pushed: " + n.getType());
        };
    }
}
