package com.vendora.dto.response;

import com.vendora.dto.BaseDto;
import com.vendora.enums.ShipmentStatus;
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
