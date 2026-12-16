package com.vendora.account.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.account.dto.DtoWebHandoffExchangeRequest;
import com.vendora.account.dto.DtoWebHandoffCode;
import com.vendora.account.dto.DtoWebHandoffSession;
import com.vendora.account.domain.User;
import com.vendora.account.internal.UserRepository;
import com.vendora.account.security.AuthCookieWriter;
import com.vendora.account.internal.WebHandoffService;
import com.vendora.shared.utils.RootEntity;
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
