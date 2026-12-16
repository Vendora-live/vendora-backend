package com.vendora.insight.web;

import com.vendora.insight.dto.DtoStoreSummary;
import com.vendora.shared.utils.RootEntity;

public interface IRestStoreSummaryController {

    RootEntity<DtoStoreSummary> getStoreSummary(Long id);
}
