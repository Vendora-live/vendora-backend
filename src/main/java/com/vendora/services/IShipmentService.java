package com.vendora.services;

import com.vendora.dto.request.DtoShipmentRequest;
import com.vendora.dto.response.DtoShipment;
import com.vendora.dto.response.DtoShipmentTracking;
import com.vendora.enums.ShipmentStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IShipmentService {

    DtoShipment initiateShipment(DtoShipmentRequest request, Long userId);

    DtoShipment updateStatusByAdmin(Long shipmentId, ShipmentStatus newStatus);

    DtoShipmentTracking findByTrackingNumber(String trackingNumber);

    DtoShipment cancelShipment(Long shipmentId);

    RestPageableEntity<DtoShipment> findAllShipments(RestPageableRequest request);

    RestPageableEntity<DtoShipment> findMyShipments(Long userId, RestPageableRequest request);

    DtoShipment findShipmentById(Long id, Long userId);

    DtoShipment findShipmentByOrderId(Long orderId, Long userId);
}
