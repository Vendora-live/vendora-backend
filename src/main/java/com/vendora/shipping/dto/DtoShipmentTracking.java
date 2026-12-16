package com.vendora.shipping.dto;

import com.vendora.shared.BaseDto;
import com.vendora.shipping.domain.ShipmentStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/** Public tracking view: deliberately has no order id and no delivery address. */
@Data
@EqualsAndHashCode(callSuper = true)
public class DtoShipmentTracking extends BaseDto {
    private String trackingNumber;
    private String warehouse;
    private String mode;
    private ShipmentStatus status;
    private LocalDateTime estimatedDeliveryDate;
}
