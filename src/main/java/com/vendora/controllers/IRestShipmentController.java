package com.vendora.controllers;

import com.vendora.dto.request.DtoShipmentRequest;
import com.vendora.dto.response.DtoShipment;
import com.vendora.dto.response.DtoShipmentTracking;
import com.vendora.enums.ShipmentStatus;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;

public interface IRestShipmentController {

    RootEntity<DtoShipment> initializeShipment(DtoShipmentRequest request, UserDetails userDetails);

    RootEntity<DtoShipment> updateShipmentStatus(Long shipmentId, ShipmentStatus newStatus);

    RootEntity<DtoShipmentTracking> trackShipment(String trackingNumber);

    RootEntity<DtoShipment> cancelShipment(Long shipmentId);

    RootEntity<RestPageableEntity<DtoShipment>> findAllShipments(RestPageableRequest request);

    RootEntity<RestPageableEntity<DtoShipment>> findMyShipments(UserDetails userDetails, RestPageableRequest request);

    RootEntity<DtoShipment> findShipmentById(Long id, UserDetails userDetails);

    RootEntity<DtoShipment> findShipmentByOrderId(Long orderId, UserDetails userDetails);
}
