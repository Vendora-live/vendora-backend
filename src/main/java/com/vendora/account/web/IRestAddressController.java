package com.vendora.account.web;

import com.vendora.account.dto.DtoAddressRequest;
import com.vendora.account.dto.DtoAddress;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import org.springframework.security.core.userdetails.UserDetails;


public interface IRestAddressController {
    RootEntity<DtoAddress> createAddress(UserDetails userDetails, DtoAddressRequest request);
    RootEntity<RestPageableEntity<DtoAddress>> findMyAddresses(UserDetails userDetails, RestPageableRequest request);
    RootEntity<DtoAddress> updateAddress(Long addressId, UserDetails userDetails, DtoAddressRequest request);
    RootEntity<Void> deleteAddress(Long addressId, UserDetails userDetails);
}
