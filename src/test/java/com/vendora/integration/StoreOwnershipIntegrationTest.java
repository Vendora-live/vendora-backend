package com.vendora.integration;

import com.vendora.account.StoreIdLookup;
import com.vendora.account.domain.RoleType;
import com.vendora.account.domain.User;
import com.vendora.store.IStoreService;
import com.vendora.store.domain.Store;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.junit.jupiter.api.Assertions.*;

/** The store lookups that replace the old User.store association. */
class StoreOwnershipIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private StoreIdLookup storeIdLookup;
    @Autowired
    private IStoreService storeService;

    @Test
    void owner_has_a_store_id_and_a_store() {
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);
        Store store = createStore(seller);

        assertEquals(store.getId(), storeIdLookup.findStoreId(seller.getId()).orElseThrow());
        assertEquals(store.getId(), storeService.findByOwnerId(seller.getId()).orElseThrow().getId());
    }

    @Test
    void user_without_store_has_neither() {
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);

        assertTrue(storeIdLookup.findStoreId(seller.getId()).isEmpty());
        assertTrue(storeService.findByOwnerId(seller.getId()).isEmpty());
    }

    @Test
    void is_owner_is_true_only_for_the_owner_of_that_store() {
        User seller = createActiveUser(uid() + "@seller.com", "pass1234", RoleType.CORPORATE);
        Store store = createStore(seller);
        User other = createActiveUser(uid() + "@other.com", "pass1234", RoleType.CORPORATE);
        createStore(other);
        User noStore = createActiveUser(uid() + "@nostore.com", "pass1234", RoleType.CORPORATE);

        assertTrue(storeService.isOwner(store.getId(), seller.getId()));
        assertFalse(storeService.isOwner(store.getId(), other.getId()));
        assertFalse(storeService.isOwner(store.getId(), noStore.getId()));
        assertFalse(storeService.isOwner(999999999L, seller.getId()));
    }
}
