package com.vendora.controllers.impl;

import com.vendora.controllers.IRestWebHandoffController;
import com.vendora.controllers.RestBaseController;
import com.vendora.dto.request.DtoWebHandoffExchangeRequest;
import com.vendora.dto.response.DtoWebHandoffCode;
import com.vendora.dto.response.DtoWebHandoffSession;
import com.vendora.entities.User;
import com.vendora.repositories.UserRepository;
import com.vendora.security.AuthCookieWriter;
import com.vendora.services.impl.WebHandoffService;
import com.vendora.utils.RootEntity;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class RestWebHandoffControllerImpl extends RestBaseController implements IRestWebHandoffController {

    private final WebHandoffService handoffService;
    private final UserRepository userRepository;
    private final AuthCookieWriter cookieWriter;

    @PostMapping("/mobile/web-handoff")
    @PreAuthorize("isAuthenticated()")
    @Override
    public RootEntity<DtoWebHandoffCode> create(Authentication auth) {
        User user = userRepository.findByEmail(auth.getName()).orElseThrow();
        return ok(new DtoWebHandoffCode(handoffService.create(user)));
    }

    @PostMapping("/web-handoff")
    @Override
    public RootEntity<DtoWebHandoffSession> exchange(@RequestBody DtoWebHandoffExchangeRequest request,
                                                     HttpServletResponse response) {
        User user = handoffService.exchange(request.getCode());
        cookieWriter.writeLogin(response, user, false);
        return ok(new DtoWebHandoffSession(user.getRoleType()));
    }
}
