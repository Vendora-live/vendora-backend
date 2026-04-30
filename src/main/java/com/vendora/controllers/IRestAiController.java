package com.vendora.controllers;

import com.vendora.dto.request.DtoAiRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.Authentication;

import java.util.Map;

public interface IRestAiController {

    RootEntity<Map<String, Object>> askIndividualAi(DtoAiRequest request, Authentication authentication);
    RootEntity<Map<String, Object>> askCorporateAi(DtoAiRequest request, Authentication authentication);
    RootEntity<Map<String, Object>> askAdminAi(DtoAiRequest request, Authentication authentication);
}
