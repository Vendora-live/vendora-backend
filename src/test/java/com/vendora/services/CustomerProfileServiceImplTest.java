package com.vendora.services;

import com.vendora.dto.request.DtoCustomerProfileRequest;
import com.vendora.entities.CustomerProfile;
import com.vendora.entities.User;
import com.vendora.mapper.CustomerProfileMapper;
import com.vendora.repositories.CustomerProfileRepository;
import com.vendora.repositories.UserRepository;
import com.vendora.services.impl.CustomerProfileServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CustomerProfileServiceImplTest {

    CustomerProfileRepository profiles = mock(CustomerProfileRepository.class);
    UserRepository users = mock(UserRepository.class);
    CustomerProfileMapper mapper = mock(CustomerProfileMapper.class);
    CustomerProfileServiceImpl service = new CustomerProfileServiceImpl(profiles, users, mapper);
    CustomerProfile profile = new CustomerProfile();

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setId(1L);
        profile.setId(5L);
        profile.setCity("Izmir");
        profile.setState("Izmir");
        profile.setCountry("TR");
        when(users.findById(1L)).thenReturn(Optional.of(user));
        when(profiles.findByUserId(1L)).thenReturn(Optional.of(profile));
        when(profiles.save(any(CustomerProfile.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void null_location_fields_stay_unchanged() {
        DtoCustomerProfileRequest req = new DtoCustomerProfileRequest();
        req.setAge(30);

        service.updateProfileByUserId(1L, req);

        assertEquals("Izmir", profile.getCity());
        assertEquals("Izmir", profile.getState());
        assertEquals("TR", profile.getCountry());
    }

    @Test
    void blank_location_fields_are_cleared() {
        DtoCustomerProfileRequest req = new DtoCustomerProfileRequest();
        req.setCity("  ");
        req.setState("");
        req.setCountry(" ");

        service.updateProfileByUserId(1L, req);

        assertNull(profile.getCity());
        assertNull(profile.getState());
        assertNull(profile.getCountry());
    }

    @Test
    void non_blank_location_fields_are_trimmed_and_set() {
        DtoCustomerProfileRequest req = new DtoCustomerProfileRequest();
        req.setCity(" Ankara ");

        service.updateProfileByUserId(1L, req);

        assertEquals("Ankara", profile.getCity());
        assertEquals("Izmir", profile.getState());
    }
}
