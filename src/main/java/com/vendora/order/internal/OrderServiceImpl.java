package com.vendora.order.internal;

import com.vendora.order.dto.DtoOrderRequest;
import com.vendora.order.dto.DtoOrder;
import com.vendora.notification.dto.DtoSseNotification;
import com.vendora.account.domain.Address;
import com.vendora.cart.domain.Cart;
import com.vendora.cart.domain.CartItem;
import com.vendora.order.domain.DiscountAllocator;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.store.domain.Store;
import com.vendora.order.domain.OrderStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IAddressService;
import com.vendora.account.IUserService;
import com.vendora.cart.ICartService;
import com.vendora.notification.IEmailService;
import com.vendora.notification.OrderMailItem;
import com.vendora.order.IOrderService;
import com.vendora.catalog.IProductService;
import com.vendora.store.IStoreService;
import com.vendora.notification.SseEmitterService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.coupon.CouponReservation;
import com.vendora.coupon.LockedCoupon;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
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
    private final IAddressService addressService;
    private final CouponReservation couponReservation;
    private final IEmailService emailService;
    private final OrderMapper orderMapper;
    private final SseEmitterService sseEmitterService;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public DtoOrder createOrder(Long userId, DtoOrderRequest request) {
        // Cart row first: a second request on the same cart waits here and then finds it empty.
        Cart cart = cartService.findEntityCartByUserIdForUpdate(userId);
        if (cart.getCartItems().isEmpty()) {
            throw new BaseException(new ErrorMessage(MessageType.CART_IS_EMPTY, userId.toString()));
        }

        Address address = addressService.getAddress(request.getAddressId());

        if (!address.getUser().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.ADDRESS_USER_MISMATCH, address.getId().toString()));
        }

        // Coupon first (row lock + re-check at current prices); ignored when it no longer applies to this cart.
        LockedCoupon coupon = null;
        if (cart.getAppliedCouponCode() != null) {
            coupon = couponReservation.lockForOrder(cart.getAppliedCouponCode(), userId,
                    storeId -> storeSubtotal(cart, storeId)).orElse(null);
        }
        Long couponStoreId = coupon != null ? coupon.storeId() : null;
        BigDecimal couponDiscount = coupon != null
                ? couponReservation.discount(coupon, storeSubtotal(cart, couponStoreId))
                : BigDecimal.ZERO;

        Order masterOrder = new Order();
        masterOrder.setUser(cart.getUser());
        masterOrder.setOrderDate(LocalDateTime.now());
        masterOrder.setAppliedCouponCode(coupon != null ? coupon.code() : null);
        masterOrder.setSubOrders(new ArrayList<>());
        masterOrder.setAddress(address);

        Map<Long, List<CartItem>> itemsByStore = cart.getCartItems().stream()
                .collect(Collectors.groupingBy(item -> item.getProduct().getStore().getId()));

        List<Long> sellerIds = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        BigDecimal grandTotal = BigDecimal.ZERO;

        for (Map.Entry<Long, List<CartItem>> entry : itemsByStore.entrySet()) {
            Long storeId = entry.getKey();
            List<CartItem> storeItems = entry.getValue();

            BigDecimal storeDiscount = storeId.equals(couponStoreId) ? couponDiscount : BigDecimal.ZERO;
            Order subOrder = createSubOrder(masterOrder, storeId, storeItems, storeDiscount);
            masterOrder.getSubOrders().add(subOrder);
            sellerIds.add(subOrder.getStore().getOwner().getId());
            subtotal = subtotal.add(subOrder.getSubtotal());
            discount = discount.add(subOrder.getDiscountAmount());
            grandTotal = grandTotal.add(subOrder.getGrandTotal());
        }

        masterOrder.setSubtotal(subtotal);
        masterOrder.setDiscountAmount(discount);
        masterOrder.setGrandTotal(grandTotal);

        Order savedMaster = orderRepository.save(masterOrder);

        if (coupon != null) {
            // Counted only when paid; the reservation holds a slot of the limit until then.
            couponReservation.reserve(coupon, cart.getUser(), savedMaster.getId());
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
    @Transactional(Transactional.TxType.MANDATORY)
    public Order lockMasterOrder(Long masterOrderId) {
        // A sub-order id is not a master order: same answer as a missing id.
        Order order = orderRepository.findByIdForUpdate(masterOrderId)
                .filter(o -> o.getParentOrder() == null)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.ORDER_NOT_FOUND, masterOrderId.toString())));
        // The lock query hands back an entity the persistence context already holds (Open-Session-in-View)
        // without reading its state again: re-read it now that the row is locked.
        entityManager.refresh(order, LockModeType.PESSIMISTIC_WRITE);
        return order;
    }

    @Override
    @Transactional
    public void markPaid(Order masterOrder) {
        boolean hasSubOrders = masterOrder.getSubOrders() != null && !masterOrder.getSubOrders().isEmpty();
        if (!hasSubOrders) {
            masterOrder.markPaid();
        }
        couponReservation.confirm(masterOrder.getId());

        // Mails are @Async: hand them plain values read here, never entities (see OrderMailItem).
        List<OrderMailItem> allItems = new ArrayList<>();

        if (hasSubOrders) {
            for (Order subOrder : masterOrder.getSubOrders()) {
                if (subOrder.getStatus() == OrderStatus.CANCELLED) {
                    continue; // defensive: a cancelled part stays cancelled, the rest is still paid
                }
                subOrder.markPaid(); // the master follows

                List<OrderMailItem> storeItems = subOrder.getOrderItems() == null ? List.of()
                        : subOrder.getOrderItems().stream().map(OrderServiceImpl::toMailItem).toList();
                allItems.addAll(storeItems);

                if (subOrder.getStore() != null && subOrder.getStore().getOwner() != null) {
                    emailService.sendNewOrderNotificationToStore(
                            subOrder.getStore().getOwner().getEmail(),
                            masterOrder.getId().toString(),
                            storeItems,
                            subOrder.getStore().getOwner().getPreferredLanguage()
                    );
                }
            }
        }

        emailService.sendOrderConfirmationEmail(
                masterOrder.getUser().getEmail(),
                masterOrder.getId().toString(),
                masterOrder.getGrandTotal(),
                allItems,
                masterOrder.getUser().getPreferredLanguage()
        );
    }

    /** Call inside the transaction (reads the product name). */
    private static OrderMailItem toMailItem(OrderItem item) {
        return new OrderMailItem(item.getProduct().getName(), item.getQuantity(), item.getPrice());
    }

    @Override
    @Transactional
    public void cancelUnpaid(Order order) {
        Long orderId = order.getId();
        boolean hasSubOrders = order.getSubOrders() != null && !order.getSubOrders().isEmpty();
        if (!hasSubOrders) {
            order.cancel();
        }

        // Restock all items of all sub-orders together so the product lock order stays ascending.
        List<OrderItem> items = new ArrayList<>();
        if (hasSubOrders) {
            for (Order subOrder : order.getSubOrders()) {
                subOrder.cancel(); // the master follows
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

    private Order createSubOrder(Order masterOrder, Long storeId, List<CartItem> cartItems, BigDecimal discount) {
        Store store = storeService.getStore(storeId);

        Order subOrder = new Order();
        subOrder.setParentOrder(masterOrder);
        subOrder.setUser(masterOrder.getUser());
        subOrder.setStore(store);
        subOrder.setOrderDate(masterOrder.getOrderDate());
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

        List<BigDecimal> shares = DiscountAllocator.allocate(discount, subOrder.getOrderItems().stream()
                .map(oi -> oi.getPrice().multiply(new BigDecimal(oi.getQuantity()))).toList());
        for (int i = 0; i < shares.size(); i++) {
            subOrder.getOrderItems().get(i).setDiscountAmount(shares.get(i));
        }
        discount = shares.stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        subOrder.setSubtotal(subTotal);
        subOrder.setDiscountAmount(discount);
        subOrder.setGrandTotal(subTotal.subtract(discount).max(BigDecimal.ZERO));
        return subOrder;
    }

    private BigDecimal storeSubtotal(Cart cart, Long storeId) {
        return cart.getCartItems().stream()
                .filter(item -> item.getProduct().getStore().getId().equals(storeId))
                .map(item -> item.getProduct().getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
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

    @Override
    public void deleteForUser(Long userId) {
        orderRepository.deleteOrderItemsByUserId(userId);
        orderRepository.deleteSubOrdersByUserId(userId);
        orderRepository.deleteAllByUserId(userId);
    }
}
