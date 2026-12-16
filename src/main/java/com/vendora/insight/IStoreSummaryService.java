package com.vendora.insight;

import com.vendora.insight.dto.DtoStoreSummary;

public interface IStoreSummaryService {

    int LOW_STOCK_THRESHOLD = 5;

    DtoStoreSummary getSummary(Long storeId);
}
