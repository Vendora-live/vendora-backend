package com.vendora.insight.web;

import com.vendora.insight.dto.DtoAiRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.Authentication;

import java.util.Map;

public interface IRestAiController {

    RootEntity<Map<String, Object>> askIndividualAi(DtoAiRequest request, Authentication authentication);
    RootEntity<Map<String, Object>> askCorporateAi(DtoAiRequest request, Authentication authentication);
    RootEntity<Map<String, Object>> askAdminAi(DtoAiRequest request, Authentication authentication);
}
