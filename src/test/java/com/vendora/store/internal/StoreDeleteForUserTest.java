package com.vendora.store.internal;

import com.vendora.store.domain.Store;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StoreDeleteForUserTest {

    @Mock StoreRepository storeRepository;
    @Mock CorporateUpdateRequestRepository corporateUpdateRequestRepository;
    @Mock com.vendora.account.IUserService userService;

    @InjectMocks StoreServiceImpl storeService;

    @Test
    void removes_the_corporate_requests_and_then_the_store_of_the_user() {
        Store store = new Store();
        when(storeRepository.findByOwnerId(9L)).thenReturn(Optional.of(store));

        storeService.deleteForUser(9L);

        InOrder order = inOrder(corporateUpdateRequestRepository, storeRepository);
        order.verify(corporateUpdateRequestRepository).deleteAllByUserId(9L);
        order.verify(storeRepository).delete(store);
    }

    @Test
    void a_user_without_a_store_only_loses_the_requests() {
        when(storeRepository.findByOwnerId(9L)).thenReturn(Optional.empty());

        storeService.deleteForUser(9L);

        verify(corporateUpdateRequestRepository).deleteAllByUserId(9L);
        verify(storeRepository, never()).delete(any(Store.class));
    }
}
