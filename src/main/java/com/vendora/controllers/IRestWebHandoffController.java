package com.vendora.controllers;

import com.vendora.dto.request.DtoWebHandoffExchangeRequest;
import com.vendora.dto.response.DtoWebHandoffCode;
import com.vendora.dto.response.DtoWebHandoffSession;
import com.vendora.utils.RootEntity;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;

public interface IRestWebHandoffController {

    RootEntity<DtoWebHandoffCode> create(Authentication auth);

    RootEntity<DtoWebHandoffSession> exchange(DtoWebHandoffExchangeRequest request, HttpServletResponse response);
}
