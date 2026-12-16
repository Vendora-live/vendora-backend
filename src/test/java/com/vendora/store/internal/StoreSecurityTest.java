package com.vendora.store.internal;

import com.vendora.account.domain.User;
import com.vendora.store.IStoreService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StoreSecurityTest {

    private final IStoreService storeService = mock(IStoreService.class);
    private final StoreSecurity storeSecurity = new StoreSecurity(storeService);

    private Authentication signedInAs(Long userId) {
        User user = new User();
        user.setId(userId);
        return new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
    }

    @Test
    void the_owner_of_the_store_passes() {
        when(storeService.isOwner(5L, 7L)).thenReturn(true);

        assertTrue(storeSecurity.isStoreOwner(signedInAs(7L), 5L));
    }

    @Test
    void anybody_else_does_not() {
        assertFalse(storeSecurity.isStoreOwner(signedInAs(8L), 5L));
    }
}
