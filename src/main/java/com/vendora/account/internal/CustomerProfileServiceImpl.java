package com.vendora.account.internal;

import com.vendora.account.dto.DtoCustomerProfileRequest;
import com.vendora.account.dto.DtoCustomerProfile;
import com.vendora.account.domain.CustomerProfile;
import com.vendora.account.domain.User;
import com.vendora.account.domain.MembershipType;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import com.vendora.account.ICustomerProfileService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CustomerProfileServiceImpl implements ICustomerProfileService {

    private final CustomerProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final CustomerProfileMapper customerProfileMapper;

    @Override
    public DtoCustomerProfile findProfileByUserId(Long userId) {
        CustomerProfile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PROFILE_NOT_FOUND, null)));
        return customerProfileMapper.toDto(profile);
    }

    @Override
    @Transactional
    public DtoCustomerProfile updateProfileByUserId(Long userId, DtoCustomerProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.USER_NOT_FOUND, userId.toString())));

        CustomerProfile profile = profileRepository.findByUserId(userId).orElse(new CustomerProfile());

        if (profile.getId() == null) {
            profile.setUser(user);
            profile.setMembershipType(MembershipType.STANDARD); // Varsayılan üyelik tipi
            profile.setCreatedAt(LocalDateTime.now());
        }

        // null = leave unchanged; blank = clear
        if (request.getFirstName() != null) {
            user.setFirstName(blankToNull(request.getFirstName()));
        }
        if (request.getLastName() != null) {
            user.setLastName(blankToNull(request.getLastName()));
        }
        userRepository.save(user);

        if (request.getAge() != null) {
            profile.setAge(request.getAge());
        }
        if (request.getCity() != null) {
            profile.setCity(blankToNull(request.getCity()));
        }
        if (request.getState() != null) {
            profile.setState(blankToNull(request.getState()));
        }
        if (request.getCountry() != null) {
            profile.setCountry(blankToNull(request.getCountry()));
        }
        profile.setUpdatedAt(LocalDateTime.now());

        CustomerProfile savedProfile = profileRepository.save(profile);
        return customerProfileMapper.toDto(savedProfile);
    }

    private static String blankToNull(String value) {
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    @Override
    @Transactional
    public DtoCustomerProfile upgradeMembershipType(Long userId, MembershipType type) {
        CustomerProfile cp = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new BaseException(new ErrorMessage(MessageType.PROFILE_NOT_FOUND, null)));

        MembershipType currentType = cp.getMembershipType();

        if (currentType == type) {
            return customerProfileMapper.toDto(cp);
        }

        if (type.ordinal() < currentType.ordinal()) {
            throw new BaseException(new ErrorMessage(MessageType.CAN_NOT_DOWN_GRADE, null));
        }

        cp.setMembershipType(type);

        CustomerProfile updated = profileRepository.save(cp);

        return customerProfileMapper.toDto(updated);
    }

}
