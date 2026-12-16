package com.vendora.shipping.web;

import com.vendora.shipping.dto.DtoShipmentRequest;
import com.vendora.shipping.dto.DtoShipment;
import com.vendora.shipping.dto.DtoShipmentTracking;
import com.vendora.shipping.domain.ShipmentStatus;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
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
