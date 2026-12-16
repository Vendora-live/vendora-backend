package com.vendora.account;

import java.util.Optional;

/** Lets the account module put a seller's store id into login responses without knowing the store module. */
public interface StoreIdLookup {

    Optional<Long> findStoreId(Long userId);
}
