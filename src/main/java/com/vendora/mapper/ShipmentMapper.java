package com.vendora.mapper;

import com.vendora.dto.response.DtoShipment;
import com.vendora.dto.response.DtoShipmentTracking;
import com.vendora.entities.Shipment;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class ShipmentMapper {

    public DtoShipment toDto(Shipment shipment) {
        DtoShipment dto = new DtoShipment();
        BeanUtils.copyProperties(shipment, dto);
        dto.setOrderId(shipment.getOrder().getId());
        if (shipment.getOrder().getAddress() != null) {
            dto.setDeliveryAddress(shipment.getOrder().getAddress().getFullAddress());
        }
        return dto;
    }

    public DtoShipmentTracking toTrackingDto(Shipment shipment) {
        DtoShipmentTracking dto = new DtoShipmentTracking();
        BeanUtils.copyProperties(shipment, dto);
        return dto;
    }
}
