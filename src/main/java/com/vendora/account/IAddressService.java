package com.vendora.account;

import com.vendora.account.dto.DtoAddressRequest;
import com.vendora.account.domain.Address;
import com.vendora.account.dto.DtoAddress;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;

public interface IAddressService {
    DtoAddress createAddress(Long userId, DtoAddressRequest request);

    RestPageableEntity<DtoAddress> findMyAddresses(Long userId, RestPageableRequest request);

    DtoAddress updateAddress(Long addressId, Long userId, DtoAddressRequest request);

    void deleteAddress(Long addressId, Long userId);

    /** The address, or ADDRESS_NOT_FOUND. Ownership is the caller's check. */
    Address getAddress(Long addressId);
}
