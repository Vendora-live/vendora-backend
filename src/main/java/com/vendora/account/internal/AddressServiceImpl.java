package com.vendora.account.internal;

import com.vendora.account.dto.DtoAddressRequest;
import com.vendora.account.dto.DtoAddress;
import com.vendora.account.domain.Address;
import com.vendora.account.domain.User;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.IAddressService;
import com.vendora.shared.utils.PagerUtil;
import com.vendora.shared.utils.RestPageableEntity;
import com.vendora.shared.utils.RestPageableRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AddressServiceImpl implements IAddressService {

    private final AddressRepository addressRepository;
    private final UserRepository userRepository;
    private final AddressMapper addressMapper;

    @Override
    public DtoAddress createAddress(Long userId, DtoAddressRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(
                        new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        Address address = new Address();
        address.setUser(user);
        BeanUtils.copyProperties(request, address);

        return addressMapper.toDto(addressRepository.save(address));
    }

    @Override
    public RestPageableEntity<DtoAddress> findMyAddresses(Long userId,RestPageableRequest request) {
        if (request.getColumnName() == null || request.getColumnName().isEmpty()) {
            request.setColumnName("id");
            request.setAsc(false);
        }

        Pageable pageable = PagerUtil.toPageable(request);

        Page<Address> addressPage = addressRepository.findByUserId(userId, pageable);

        List<DtoAddress> dtoList = addressPage.getContent().stream()
                .map(addressMapper::toDto)
                .toList();

        return PagerUtil.toPageableResponse(addressPage, dtoList);
    }

    @Override
    public DtoAddress updateAddress(Long addressId, Long userId, DtoAddressRequest request) {
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new BaseException(
                        new ErrorMessage(MessageType.ADDRESS_NOT_FOUND, addressId.toString())));

        if (!address.getUser().getId().equals(userId)) {
            throw new BaseException(
                    new ErrorMessage(MessageType.UNAUTHORIZED, null));
        }

        BeanUtils.copyProperties(request, address);
        return addressMapper.toDto(addressRepository.save(address));
    }

    @Override
    public Address getAddress(Long addressId) {
        return addressRepository.findById(addressId)
                .orElseThrow(() -> new BaseException(
                        new ErrorMessage(MessageType.ADDRESS_NOT_FOUND, addressId.toString())));
    }

    @Override
    public void deleteAddress(Long addressId, Long userId) {
        Address address = addressRepository.findById(addressId)
                .orElseThrow(() -> new BaseException(
                        new ErrorMessage(MessageType.ADDRESS_NOT_FOUND, addressId.toString())));

        if (!address.getUser().getId().equals(userId)) {
            throw new BaseException(
                    new ErrorMessage(MessageType.UNAUTHORIZED, null));
        }

        addressRepository.delete(address);
    }

}
