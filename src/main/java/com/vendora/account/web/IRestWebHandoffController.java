package com.vendora.account.web;

import com.vendora.account.dto.DtoWebHandoffExchangeRequest;
import com.vendora.account.dto.DtoWebHandoffCode;
import com.vendora.account.dto.DtoWebHandoffSession;
import com.vendora.shared.utils.RootEntity;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;

public interface IRestWebHandoffController {

    RootEntity<DtoWebHandoffCode> create(Authentication auth);

    RootEntity<DtoWebHandoffSession> exchange(DtoWebHandoffExchangeRequest request, HttpServletResponse response);
}
