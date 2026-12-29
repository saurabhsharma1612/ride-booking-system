package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.DriverOnboardingDto;
import com.saurabh.ridebooking.dto.LocationDto;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.Role;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.repository.WalletRepository;
import com.saurabh.ridebooking.services.LoginSessionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.GeometryFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DriverOnboardingTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aNewDriverIsShownAsAvailable() {
        User user = new User();
        user.setEmail("rider@example.com");
        user.setRoles(Set.of(Role.USER));
        UserRepository userRepository = mock(UserRepository.class);
        DriverRepository driverRepository = mock(DriverRepository.class);
        when(userRepository.findByEmail("rider@example.com")).thenReturn(Optional.of(user));
        when(driverRepository.findByUser(user)).thenReturn(Optional.empty());
        when(driverRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        AuthServiceImpl authService = new AuthServiceImpl(
                userRepository,
                mock(RiderRepository.class),
                mock(WalletRepository.class),
                driverRepository,
                mock(PasswordEncoder.class),
                mock(AuthenticationManager.class),
                mock(LoginSessionService.class),
                new GeometryFactory()
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("rider@example.com", null)
        );
        LocationDto location = new LocationDto();
        location.setLatitude(12.97);
        location.setLongitude(77.59);
        DriverOnboardingDto onboarding = new DriverOnboardingDto();
        onboarding.setCurrentLocation(location);

        DriverDto driver = authService.onboardNewDriver(onboarding);

        assertTrue(driver.isAvailable());
    }
}
