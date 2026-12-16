package com.vendora.cart.internal;

import com.vendora.cart.ICartService;
import com.vendora.store.CorporateUpgradeApproved;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CorporateUpgradeApprovedListener {

    private final ICartService cartService;

    /** Plain synchronous listener: runs in the publisher's transaction and its exceptions reach the publisher. */
    @EventListener
    public void onCorporateUpgradeApproved(CorporateUpgradeApproved event) {
        cartService.deleteForUser(event.userId());
    }
}
