package com.vendora.services;

import com.vendora.dto.request.DtoAddressRequest;
import com.vendora.dto.response.DtoAddress;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;

public interface IAddressService {
    DtoAddress createAddress(Long userId, DtoAddressRequest request);

    RestPageableEntity<DtoAddress> findMyAddresses(Long userId, RestPageableRequest request);

    DtoAddress updateAddress(Long addressId, Long userId, DtoAddressRequest request);

    void deleteAddress(Long addressId, Long userId);
}
