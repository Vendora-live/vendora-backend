package com.vendora.account.web;

import com.vendora.shared.web.RestBaseController;
import com.vendora.account.dto.DtoAddressRequest;
import com.vendora.account.dto.DtoAddress;
import com.vendora.account.domain.User;
import com.vendora.account.IAddressService;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import com.vendora.shared.utils.RootEntity;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/addresses")
@RequiredArgsConstructor
public class RestAddressControllerImpl extends RestBaseController implements IRestAddressController {

    private final IAddressService addressService;

    @PostMapping()
    @Override
    public RootEntity<DtoAddress> createAddress(@AuthenticationPrincipal UserDetails userDetails, @Valid @RequestBody DtoAddressRequest request) {
        return ok(addressService.createAddress(getUserIdFromToken(userDetails), request));
    }

    @GetMapping("/my-addresses")
    @Override
    public RootEntity<RestPageableEntity<DtoAddress>> findMyAddresses(@AuthenticationPrincipal UserDetails userDetails, @ModelAttribute RestPageableRequest request) {
        return ok(addressService.findMyAddresses(getUserIdFromToken(userDetails), request));
    }

    @PutMapping("/{addressId}")
    @Override
    public RootEntity<DtoAddress> updateAddress(@PathVariable Long addressId, @AuthenticationPrincipal UserDetails userDetails, @Valid @RequestBody DtoAddressRequest request) {
        return ok(addressService.updateAddress(addressId, getUserIdFromToken(userDetails), request));
    }

    @DeleteMapping("/{addressId}")
    @Override
    public RootEntity<Void> deleteAddress(@PathVariable Long addressId, @AuthenticationPrincipal UserDetails userDetails) {
        addressService.deleteAddress(addressId, getUserIdFromToken(userDetails));
        return ok();
    }

    private Long getUserIdFromToken(UserDetails userDetails) {
        return ((User) userDetails).getId();
    }
}
