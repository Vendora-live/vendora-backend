package com.vendora.shared.web;

import com.vendora.shared.utils.RootEntity;
import com.vendora.shared.utils.TokenUtil;
import org.springframework.security.core.userdetails.UserDetails;

public class RestBaseController {

    public <T> RootEntity<T> ok(T payload) {
        return RootEntity.ok(payload);
    }

    public <T> RootEntity<T> error(String errorMessage) {
        return RootEntity.error(errorMessage);
    }

    public RootEntity<Void> ok() {
        return RootEntity.ok();
    }

    protected Long getUserIdByToken(UserDetails userDetails) {
        return TokenUtil.getUserIdByToken(userDetails);
    }
}
