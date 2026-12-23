package com.vendora.shipping.internal;

import com.vendora.shipping.dto.DtoShipmentRequest;
import com.vendora.shipping.dto.DtoShipment;
import com.vendora.shipping.dto.DtoShipmentTracking;
import com.vendora.order.domain.Order;
import com.vendora.shipping.domain.Shipment;
import com.vendora.account.domain.User;
import com.vendora.order.domain.OrderStatus;
import com.vendora.account.domain.RoleType;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.order.IOrderService;
import com.vendora.order.SubOrderStatusChanged;
import com.vendora.account.IUserService;
import com.vendora.shipping.IShipmentService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Consumer;

@Service
@Transactional
@RequiredArgsConstructor
public class ShipmentServiceImpl implements IShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final IOrderService orderService;
    private final IUserService userService;
    private final ApplicationEventPublisher events;
    private final ShipmentMapper shipmentMapper;

    @Override
    @Transactional
    public DtoShipment initiateShipment(DtoShipmentRequest request, Long userId) {
        Order childOrder = orderService.findEntityOrderById(request.getChildOrderId());

        if (!childOrder.getStore().getOwner().getId().equals(userId)) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You can only ship orders belonging to your own store."));
        }

        if (childOrder.getStore() == null) {
            throw new BaseException(new ErrorMessage(MessageType.SHIPMENT_FOR_NOT_CHILD_ORDER, request.getChildOrderId().toString()));
        }

        if (childOrder.getStatus() != OrderStatus.PAID) {
            throw new BaseException(new ErrorMessage(MessageType.ORDER_NOT_PAID, request.getChildOrderId().toString()));
        }

        String trackingNumber = "FRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Shipment shipment = new Shipment();
        shipment.setOrder(childOrder);
        shipment.setWarehouse(request.getWarehouse());
        shipment.setMode(request.getMode());
        shipment.setTrackingNumber(trackingNumber);
        shipment.setStatus(ShipmentStatus.IN_TRANSIT); // Mağaza verince direkt "Yolda" başlasın
        shipment.setCreatedAt(LocalDateTime.now());
        shipment.setUpdatedAt(LocalDateTime.now());
        shipment.setEstimatedDeliveryDate(LocalDateTime.now().plusDays(3));

        changeStatus(childOrder, Order::markShipped);

        return shipmentMapper.toDto(shipmentRepository.save(shipment));
    }

    @Override
    @Transactional
    public DtoShipment updateStatusByAdmin(Long shipmentId, ShipmentStatus newStatus) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.SHIPMENT_TRACK_NOT_FOUND, shipmentId.toString())));

        shipment.setStatus(newStatus);
        shipment.setUpdatedAt(LocalDateTime.now());

        if (newStatus == ShipmentStatus.DELIVERED) {
            Order childOrder = shipment.getOrder();

            boolean allDelivered = shipmentRepository.findAllByOrderId(childOrder.getId()).stream()
                    .filter(s -> s.getStatus() != ShipmentStatus.CANCELLED)
                    .allMatch(s -> s.getStatus() == ShipmentStatus.DELIVERED);

            changeStatus(childOrder, order -> order.markDelivered(allDelivered));
        }

        return shipmentMapper.toDto(shipmentRepository.save(shipment));
    }

    @Override
    public DtoShipmentTracking findByTrackingNumber(String trackingNumber) {
        Shipment shipment = shipmentRepository.findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.SHIPMENT_NOT_FOUND_FOR_TR_NUM, trackingNumber)));
        return shipmentMapper.toTrackingDto(shipment);
    }

    @Override
    @Transactional
    public DtoShipment cancelShipment(Long shipmentId) {
        Shipment shipment = shipmentRepository.findById(shipmentId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.SHIPMENT_NOT_FOUND, shipmentId.toString())));

        if (shipment.getStatus() == ShipmentStatus.IN_TRANSIT ||
                shipment.getStatus() == ShipmentStatus.DELIVERED ||
                shipment.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY) {
            throw new BaseException(new ErrorMessage(MessageType.SHIPMENT_CAN_NOT_CANCEL, shipmentId.toString()));
        }

        shipment.setStatus(ShipmentStatus.CANCELLED);
        shipment.setUpdatedAt(LocalDateTime.now());

        Shipment canceledShipment = shipmentRepository.save(shipment);

        Order childOrder = shipment.getOrder();

        boolean hasOtherActiveShipments = shipmentRepository.findAllByOrderId(childOrder.getId()).stream()
                .anyMatch(s -> s.getStatus() != ShipmentStatus.CANCELLED);

        if (!hasOtherActiveShipments) {
            changeStatus(childOrder, Order::markShipmentsCancelled);
        }

        return shipmentMapper.toDto(canceledShipment);
    }

    @Override
    public RestPageableEntity<DtoShipment> findAllShipments(RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Shipment> shipmentPage = shipmentRepository.findAll(pageable);

        List<DtoShipment> dtoList = shipmentPage.getContent().stream()
                .map(shipmentMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(shipmentPage, dtoList);
    }

    @Override
    public RestPageableEntity<DtoShipment> findMyShipments(Long userId, RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Shipment> shipmentPage = shipmentRepository.findByStoreOwnerId(userId, pageable);

        List<DtoShipment> dtoList = shipmentPage.getContent().stream()
                .map(shipmentMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(shipmentPage, dtoList);
    }

    @Override
    public DtoShipment findShipmentById(Long id, Long userId) {
        Shipment shipment = shipmentRepository.findById(id)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.SHIPMENT_NOT_FOUND, id.toString())));

        verifyShipmentAccess(shipment.getOrder(), userId);

        return shipmentMapper.toDto(shipment);
    }

    @Override
    public DtoShipment findShipmentByOrderId(Long orderId, Long userId) {
        Shipment shipment = shipmentRepository.findFirstByOrderIdOrderByIdDesc(orderId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.SHIPMENT_NOT_FOUND_FOR_ORDER_ID, orderId.toString())));

        verifyShipmentAccess(shipment.getOrder(), userId);

        return shipmentMapper.toDto(shipment);
    }

    private void changeStatus(Order subOrder, Consumer<Order> transition) {
        OrderStatus from = subOrder.getStatus();
        transition.accept(subOrder);
        if (subOrder.getStatus() != from) {
            events.publishEvent(SubOrderStatusChanged.of(subOrder.getId(), subOrder.getParentOrder().getId(),
                    from, subOrder.getStatus()));
        }
    }

    @Override
    public Optional<String> findTrackingNumber(Long subOrderId) {
        return shipmentRepository.findFirstByOrderIdOrderByIdDesc(subOrderId).map(Shipment::getTrackingNumber);
    }

    private void verifyShipmentAccess(Order order, Long userId) {
        User currentUser = userService.getUser(userId);

        boolean isAdmin = currentUser.getRoleType() == RoleType.ADMIN;
        boolean isBuyer = order.getUser().getId().equals(userId);
        boolean isSeller = order.getStore().getOwner().getId().equals(userId);

        if (!isAdmin && !isBuyer && !isSeller) {
            throw new BaseException(new ErrorMessage(MessageType.UNAUTHORIZED, "You do not have permission to view this shipping information."));
        }
    }

    @Override
    public void deleteForUser(Long userId) {
        shipmentRepository.deleteAllByUserId(userId);
    }
}
