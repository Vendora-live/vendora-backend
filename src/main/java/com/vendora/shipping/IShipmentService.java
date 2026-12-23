package com.vendora.shipping;

import com.vendora.shipping.dto.DtoShipmentRequest;
import com.vendora.shipping.dto.DtoShipment;
import com.vendora.shipping.dto.DtoShipmentTracking;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

import java.util.Optional;

public interface IShipmentService {

    DtoShipment initiateShipment(DtoShipmentRequest request, Long userId);

    DtoShipment updateStatusByAdmin(Long shipmentId, ShipmentStatus newStatus);

    DtoShipmentTracking findByTrackingNumber(String trackingNumber);

    DtoShipment cancelShipment(Long shipmentId);

    RestPageableEntity<DtoShipment> findAllShipments(RestPageableRequest request);

    RestPageableEntity<DtoShipment> findMyShipments(Long userId, RestPageableRequest request);

    DtoShipment findShipmentById(Long id, Long userId);

    DtoShipment findShipmentByOrderId(Long orderId, Long userId);

    /** Of the newest shipment of this sub-order. */
    Optional<String> findTrackingNumber(Long subOrderId);

    void deleteForUser(Long userId);
}
