package com.vendora.order.internal;

import com.stripe.exception.StripeException;
import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.order.dto.DtoOrder;
import com.vendora.notification.dto.DtoSseNotification;
import com.vendora.account.domain.Address;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.domain.CartItem;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.payment.domain.Payment;
import com.vendora.store.domain.Store;
import com.vendora.order.domain.OrderStatus;
import com.vendora.payment.domain.PaymentStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IAddressService;
import com.vendora.account.IUserService;
import com.vendora.coupon.ICouponService;
import com.vendora.cart.ICartService;
import com.vendora.notification.IEmailService;
import com.vendora.order.IOrderService;
import com.vendora.catalog.IProductService;
import com.vendora.store.IStoreService;
import com.vendora.notification.SseEmitterService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.coupon.CouponReservation;
import com.vendora.payment.PaymentReconciler;
import com.vendora.payment.PaymentRecords;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements IOrderService {

    private final OrderRepository orderRepository;
    private final ICartService cartService;
    private final IProductService productService;
    private final IUserService userService;
    private final IStoreService storeService;
    private final PaymentRecords paymentRecords;
    private final IAddressService addressService;
    private final ICouponService couponService;
    private final CouponReservation couponReservation;
    private final PaymentReconciler paymentReconciler;
    private final IEmailService emailService;
    private final OrderMapper orderMapper;
    private final SseEmitterService sseEmitterService;

    @Override
    @Transactional
    public DtoOrder createOrder(Long userId, DtoOrderRequest request) {
        Cart cart = cartService.findEntityCartByUserId(userId);
        if (cart.getCartItems().isEmpty()) {
            throw new BaseException(new ErrorMessage(MessageType.CART_IS_EMPTY, userId.toString()));
        }

        Address address = addressService.getAddress(request.getAddressId());

        if (!address.getUser().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.ADDRESS_USER_MISMATCH, address.getId().toString()));
        }

        BigDecimal discount = cart.getDiscountAmount() != null ? cart.getDiscountAmount() : BigDecimal.ZERO;
        BigDecimal subtotal = cart.getTotalPrice();
        BigDecimal grandTotal = subtotal.subtract(discount).max(BigDecimal.ZERO);

        Order masterOrder = new Order();
        masterOrder.setUser(cart.getUser());
        masterOrder.setOrderDate(LocalDateTime.now());
        masterOrder.setStatus(OrderStatus.PENDING);
        masterOrder.setSubtotal(subtotal);
        masterOrder.setDiscountAmount(discount);
        masterOrder.setGrandTotal(grandTotal);
        masterOrder.setAppliedCouponCode(cart.getAppliedCouponCode());
        masterOrder.setSubOrders(new ArrayList<>());
        masterOrder.setAddress(address);

        Map<Long, List<CartItem>> itemsByStore = cart.getCartItems().stream()
                .collect(Collectors.groupingBy(item -> item.getProduct().getStore().getId()));

        List<Long> sellerIds = new ArrayList<>();

        for (Map.Entry<Long, List<CartItem>> entry : itemsByStore.entrySet()) {
            Long storeId = entry.getKey();
            List<CartItem> storeItems = entry.getValue();

            Order subOrder = createSubOrder(masterOrder, storeId, storeItems);
            masterOrder.getSubOrders().add(subOrder);
            sellerIds.add(subOrder.getStore().getOwner().getId());
        }

        Order savedMaster = orderRepository.save(masterOrder);

        if (cart.getAppliedCouponCode() != null) {
            // Counted only when paid; the reservation holds a slot of the limit until then.
            couponService.findCoupon(cart.getAppliedCouponCode()).ifPresent(coupon ->
                    couponReservation.reserve(coupon, cart.getUser(), savedMaster.getId()));
        }

        updateStocks(cart.getCartItems());
        cartService.clearCart(userId);

        sellerIds.forEach(sellerId ->
                sseEmitterService.sendToUser(sellerId, "NEW_ORDER",
                        new DtoSseNotification("NEW_ORDER", "You have a new order!")));

        return orderMapper.toDto(savedMaster);
    }

    @Override
    public RestPageableEntity<DtoOrder> findMyOrders(Long userId, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Order> masterOrder = orderRepository.findByUserIdAndParentOrderIsNullOrderByOrderDateDesc(userId, pageable);

        List<DtoOrder> dtoList = masterOrder.getContent().stream()
                .map(orderMapper::toDto)
                .toList();
        return PagerUtil.toPageableResponse(masterOrder, dtoList);
    }

    @Override
    @Transactional
    public DtoOrder findOrderById(Long orderId, Long callerId, boolean isAdmin) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.ORDER_NOT_FOUND, orderId.toString())));

        if (!isAdmin && !canViewOrder(order, callerId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You can not view this order."));
        }

        return orderMapper.toDto(order);
    }

    private boolean canViewOrder(Order order, Long callerId) {
        if (order.getUser().getId().equals(callerId)) {
            return true;
        }
        return isStoreOwnedBy(order.getStore(), callerId);
    }

    private boolean isStoreOwnedBy(Store store, Long userId) {
        return store != null && store.getOwner() != null && store.getOwner().getId().equals(userId);
    }

    @Override
    @Transactional
    public void cancelOrder(Long orderId, Long userId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.ORDER_NOT_FOUND, orderId.toString())));

        if (!order.getUser().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You can not cancel this order."));
        }

        if (!order.getStatus().equals(OrderStatus.PENDING)) {
            throw new BaseException(new ErrorMessage(MessageType.ORDER_CANNOT_BE_CANCELLED, order.getStatus().name()));
        }

        // Ask Stripe first: a lost webhook leaves a charged order PENDING here (it gets marked
        // PAID instead), and an open payment is closed so it can't be paid after cancelling.
        Payment payment = paymentRecords.findByOrderId(orderId).orElse(null);
        if (payment != null) {
            boolean unpaid;
            try {
                unpaid = paymentReconciler.closeIfUnpaid(payment);
            } catch (StripeException e) {
                throw new BaseException(new ErrorMessage(MessageType.ORDER_CANNOT_BE_CANCELLED, "payment check failed, try again"));
            }
            if (!unpaid) {
                throw new BaseException(new ErrorMessage(MessageType.ORDER_CANNOT_BE_CANCELLED, "payment already received"));
            }
        }

        cancelUnpaid(order);
        emailService.sendOrderCancellationEmail(order.getUser().getEmail(), orderId.toString(), "Your own choice", order.getUser().getPreferredLanguage());
    }

    @Override
    @Transactional
    public boolean expireUnpaidOrder(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.PENDING) return false;
        cancelUnpaid(order);
        return true;
    }

    /** PENDING → CANCELLED: payment failed, stock back, coupon reservation freed. */
    private void cancelUnpaid(Order order) {
        Long orderId = order.getId();
        order.setStatus(OrderStatus.CANCELLED);

        paymentRecords.findByOrderId(orderId).ifPresent(payment -> {
            payment.setStatus(PaymentStatus.FAILED);
            paymentRecords.save(payment);
        });

        // Restock all items of all sub-orders together so the product lock order stays ascending.
        List<OrderItem> items = new ArrayList<>();
        if (order.getSubOrders() != null && !order.getSubOrders().isEmpty()) {
            for (Order subOrder : order.getSubOrders()) {
                subOrder.setStatus(OrderStatus.CANCELLED);
                items.addAll(subOrder.getOrderItems());
            }
        } else {
            items.addAll(order.getOrderItems());
        }
        restockItems(items);

        couponReservation.release(orderId);
        orderRepository.save(order);
    }

    @Override
    public RestPageableEntity<DtoOrder> findOrdersByStoreId(Long storeId, Long userId, RestPageableRequest request) {
        userService.getUser(userId);

        if (!storeService.isOwner(storeId, userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, null));
        }

        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Order> subOrders = orderRepository.findByStoreIdOrderByOrderDateDesc(storeId, pageable);

        List<DtoOrder> dtoList = subOrders.getContent().stream()
                .map(orderMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(subOrders, dtoList);
    }

    @Override
    public RestPageableEntity<DtoOrder> findAllOrders(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Order> orderPage = orderRepository.findAll(pageable);

        List<DtoOrder> dtoList = orderPage.getContent().stream()
                .map(orderMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(orderPage, dtoList);
    }

    @Override
    public Order findEntityOrderById(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.ORDER_NOT_FOUND, orderId.toString())));
    }

    @Override
    public Optional<OrderItem> findOrderItemOfUser(Long orderItemId, Long userId) {
        return orderRepository.findOrderItemByIdAndUserId(orderItemId, userId);
    }

    @Override
    public boolean hasUserReceivedProduct(Long userId, Long productId) {
        return orderRepository.hasUserPurchasedAndReceivedProduct(userId, productId, OrderStatus.DELIVERED);
    }

    @Override
    public boolean hasUserReceivedOrderFromStore(Long userId, Long storeId) {
        return orderRepository.hasUserReceivedOrderFromStore(userId, storeId, OrderStatus.DELIVERED);
    }

    @Override
    public List<Order> findUnpaidMasterOrdersBefore(LocalDateTime cutoff) {
        return orderRepository.findByStatusAndParentOrderIsNullAndOrderDateBefore(OrderStatus.PENDING, cutoff);
    }

    @Override
    public List<Order> findAllByStoreId(Long storeId) {
        return orderRepository.findAllByStoreId(storeId);
    }

    @Override
    public long countSubOrdersByStatus(Long storeId, OrderStatus status) {
        return orderRepository.countByStoreIdAndParentOrderIsNotNullAndStatus(storeId, status);
    }

    @Override
    public BigDecimal sumSubOrderTotalsSince(Long storeId, LocalDateTime since, Collection<OrderStatus> excluded) {
        return orderRepository.sumSubOrderTotalsSince(storeId, since, excluded);
    }

    @Override
    public void processItemRefund(Order order, OrderItem itemToRefund) {
        productService.increaseStock(itemToRefund.getProduct().getId(), itemToRefund.getQuantity());
        orderRepository.save(order);
    }

    private Order createSubOrder(Order masterOrder, Long storeId, List<CartItem> cartItems) {
        Store store = storeService.getStore(storeId);

        Order subOrder = new Order();
        subOrder.setParentOrder(masterOrder);
        subOrder.setUser(masterOrder.getUser());
        subOrder.setStore(store);
        subOrder.setOrderDate(masterOrder.getOrderDate());
        subOrder.setStatus(OrderStatus.PENDING);
        subOrder.setOrderItems(new ArrayList<>());
        subOrder.setAddress(masterOrder.getAddress());

        BigDecimal subTotal = BigDecimal.ZERO;

        for (CartItem ci : cartItems) {
            OrderItem oi = new OrderItem();
            oi.setOrder(subOrder);
            oi.setProduct(ci.getProduct());
            oi.setPrice(ci.getProduct().getUnitPrice());
            oi.setQuantity(ci.getQuantity());

            subOrder.getOrderItems().add(oi);
            subTotal = subTotal.add(oi.getPrice().multiply(new BigDecimal(oi.getQuantity())));
        }

        subOrder.setGrandTotal(subTotal);
        return subOrder;
    }

    private void updateStocks(List<CartItem> items) {
        // Ascending product id over the whole cart: same lock order everywhere, so no deadlocks.
        List<CartItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(item -> item.getProduct().getId()));
        for (CartItem item : sorted) {
            productService.reduceStock(item.getProduct().getId(), item.getQuantity());
        }
    }

    private void restockItems(List<OrderItem> orderItems) {
        List<OrderItem> sorted = new ArrayList<>(orderItems);
        sorted.sort(Comparator.comparing(item -> item.getProduct().getId()));
        for (OrderItem item : sorted) {
            productService.increaseStock(item.getProduct().getId(), item.getQuantity());
        }
    }

    void updateMasterOrderStatus(Order masterOrder) {
        List<OrderStatus> subStatuses = masterOrder.getSubOrders().stream()
                .map(Order::getStatus)
                .toList();

        List<OrderStatus> activeStatuses = subStatuses.stream()
                .filter(s -> s != OrderStatus.CANCELLED)
                .toList();

        if (activeStatuses.isEmpty()) {
            masterOrder.setStatus(OrderStatus.CANCELLED);
            orderRepository.save(masterOrder);
            return;
        }

        boolean allSame = activeStatuses.stream().allMatch(s -> s == activeStatuses.get(0));
        if (allSame) {
            masterOrder.setStatus(activeStatuses.get(0));
            orderRepository.save(masterOrder);
            return;
        }

        boolean anyRefunded = activeStatuses.contains(OrderStatus.REFUNDED)
                || activeStatuses.contains(OrderStatus.PARTIALLY_REFUNDED);

        if (anyRefunded) {
            masterOrder.setStatus(OrderStatus.PARTIALLY_REFUNDED);
        } else if (activeStatuses.contains(OrderStatus.DELIVERED)) {
            masterOrder.setStatus(OrderStatus.PARTIALLY_DELIVERED);
        } else if (activeStatuses.contains(OrderStatus.SHIPPED)) {
            masterOrder.setStatus(OrderStatus.PARTIALLY_SHIPPED);
        } else {
            masterOrder.setStatus(OrderStatus.PENDING);
        }

        orderRepository.save(masterOrder);
    }


    @Override
    public void deleteForUser(Long userId) {
        orderRepository.deleteOrderItemsByUserId(userId);
        orderRepository.deleteSubOrdersByUserId(userId);
        orderRepository.deleteAllByUserId(userId);
    }
}
