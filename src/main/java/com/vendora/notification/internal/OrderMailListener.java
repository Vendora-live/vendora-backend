package com.vendora.notification.internal;

import com.vendora.account.domain.User;
import com.vendora.mail.MailLayout;
import com.vendora.order.CancelReason;
import com.vendora.order.OrderCancelled;
import com.vendora.order.OrderPaid;
import com.vendora.order.SubOrderStatusChanged;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shared.DomainEvent;
import com.vendora.shipping.IShipmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.stream.Stream;

/**
 * Order mails. One listener per mail, so a failed one is retried alone (EventRetryJob); each ends only when
 * the transport has taken the mail. Not {@code @ApplicationModuleListener}: that would hold a transaction and
 * its database connection while the mail is being sent. The ids are stored in event_publication: never rename them.
 */
@Component
@RequiredArgsConstructor
class OrderMailListener {

    private static final String CARRIER = "UPS"; // the real carrier comes with the shipping module (5.7)

    private final OrderReader orders;
    private final IShipmentService shipmentService;
    private final MailLayout layout;
    private final MailTransport transport;

    /** Who gets the mail, in which language, and what it says; built inside the read transaction. */
    private record Letter(Long recipientId, String to, String lang, MailTemplate template) {

        static Letter toUser(User user, MailTemplate template) {
            return new Letter(user.getId(), user.getEmail(), user.getPreferredLanguage(), template);
        }
    }

    @Async
    @TransactionalEventListener(id = "mail.order-confirmation")
    void confirmOrder(OrderPaid event) {
        orders.read(event.masterOrderId(), order -> Letter.toUser(order.getUser(), new OrderConfirmationMail(layout,
                        order.getId().toString(), order.getGrandTotal(),
                        activeSubOrders(order).flatMap(sub -> mailItems(sub).stream()).toList())))
                .ifPresent(letter -> send(event, "order-confirmation", letter));
    }

    @Async
    @TransactionalEventListener(id = "mail.store-new-order")
    void tellStores(OrderPaid event) {
        List<Letter> letters = orders.read(event.masterOrderId(), order -> activeSubOrders(order)
                .filter(sub -> sub.getStore() != null && sub.getStore().getOwner() != null)
                .map(sub -> new Letter(sub.getStore().getId(), sub.getStore().getOwner().getEmail(),
                        sub.getStore().getOwner().getPreferredLanguage(),
                        new StoreNewOrderMail(layout, order.getId().toString(), mailItems(sub))))
                .toList()).orElse(List.of());

        // Every store gets its try; one failure then keeps the event open and the keys stop repeats to the others.
        RuntimeException failure = null;
        for (Letter letter : letters) {
            try {
                send(event, "store-new-order", letter);
            } catch (RuntimeException e) {
                failure = e;
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    @Async
    @TransactionalEventListener(id = "mail.order-cancellation")
    void confirmCancellation(OrderCancelled event) {
        if (event.reason() != CancelReason.BUYER) {
            return; // an order nobody paid for closes silently
        }
        orders.read(event.masterOrderId(), order -> Letter.toUser(order.getUser(),
                        new OrderCancellationMail(layout, order.getId().toString(), "Your own choice", "Kendi isteğiniz")))
                .ifPresent(letter -> send(event, "order-cancellation", letter));
    }

    @Async
    @TransactionalEventListener(id = "mail.shipment")
    void tellBuyerAboutShipment(SubOrderStatusChanged event) {
        // The buyer knows the master order number; sub-orders never show up in the shop.
        String orderNumber = event.masterOrderId().toString();
        if (event.to() == OrderStatus.SHIPPED) {
            shipmentService.findTrackingNumber(event.subOrderId())
                    .flatMap(tracking -> orders.read(event.subOrderId(), sub -> Letter.toUser(sub.getUser(),
                            new ShipmentCreatedMail(layout, orderNumber, tracking, CARRIER))))
                    .ifPresent(letter -> send(event, "shipment-created", letter));
        } else if (event.to() == OrderStatus.DELIVERED) {
            orders.read(event.subOrderId(), sub -> Letter.toUser(sub.getUser(), new OrderDeliveredMail(layout, orderNumber)))
                    .ifPresent(letter -> send(event, "order-delivered", letter));
        }
    }

    private void send(DomainEvent event, String type, Letter letter) {
        MailTemplate.Rendered mail = letter.template().render(letter.lang());
        transport.send(new OutgoingMail(event.eventId() + ":" + type + ":" + letter.recipientId(),
                letter.to(), mail.subject(), mail.html()));
    }

    private static Stream<Order> activeSubOrders(Order master) {
        return master.getSubOrders().stream().filter(sub -> sub.getStatus() != OrderStatus.CANCELLED);
    }

    private static List<OrderMailItem> mailItems(Order subOrder) {
        return subOrder.getOrderItems().stream().map(OrderMailListener::mailItem).toList();
    }

    private static OrderMailItem mailItem(OrderItem item) {
        return new OrderMailItem(item.getProduct().getName(), item.getQuantity(), item.getPrice());
    }
}
