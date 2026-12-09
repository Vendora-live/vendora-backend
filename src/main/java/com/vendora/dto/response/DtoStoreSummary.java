package com.vendora.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DtoStoreSummary {
    private long toShip;
    private long pendingRefunds;
    private long unansweredQuestions;
    private long lowStock;
    private BigDecimal todaySales;
}
