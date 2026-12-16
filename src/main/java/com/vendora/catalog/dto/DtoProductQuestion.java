package com.vendora.catalog.dto;

import com.vendora.shared.BaseDto;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class DtoProductQuestion extends BaseDto {

    private Long productId;
    private String productName;
    private String customerName;
    private String questionText;
    private String answerText;
    private LocalDateTime answeredAt;
    private boolean answered;
}
