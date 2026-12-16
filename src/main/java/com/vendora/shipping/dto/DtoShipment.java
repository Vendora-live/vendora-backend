package com.vendora.shipping.dto;

import com.vendora.shared.BaseDto;
import com.vendora.shipping.domain.ShipmentStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoShipment extends BaseDto {
    private Long orderId;
    private String trackingNumber;
    private String warehouse;
    private String mode;
    private ShipmentStatus status;
    private LocalDateTime estimatedDeliveryDate;
    private String deliveryAddress;
}
