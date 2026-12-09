package com.vendora.services;

import com.vendora.dto.response.DtoStoreSummary;

public interface IStoreSummaryService {

    int LOW_STOCK_THRESHOLD = 5;

    DtoStoreSummary getSummary(Long storeId);
}
