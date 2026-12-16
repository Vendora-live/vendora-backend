package com.vendora.insight;

import com.vendora.insight.dto.DtoAiRequest;
import org.springframework.security.core.Authentication;

import java.util.Map;

public interface IAiService {
    Map<String, Object> askAiIndividual(DtoAiRequest request, Authentication authentication);

    Map<String, Object> askAiCorporate(DtoAiRequest request, Authentication authentication);

    Map<String, Object> askAiAdmin(DtoAiRequest request, Authentication authentication);
}
