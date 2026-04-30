package com.vendora.controllers;

import com.vendora.dto.request.DtoAddressRequest;
import com.vendora.dto.response.DtoAddress;
import com.vendora.utils.RestPageableEntity;
import com.vendora.utils.RestPageableRequest;
import com.vendora.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;


public interface IRestAddressController {
    RootEntity<DtoAddress> createAddress(UserDetails userDetails, DtoAddressRequest request);
    RootEntity<RestPageableEntity<DtoAddress>> findMyAddresses(UserDetails userDetails, RestPageableRequest request);
    RootEntity<DtoAddress> updateAddress(Long addressId, UserDetails userDetails, DtoAddressRequest request);
    RootEntity<Void> deleteAddress(Long addressId, UserDetails userDetails);
}
