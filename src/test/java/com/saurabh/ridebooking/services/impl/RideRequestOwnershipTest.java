package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.LocationDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.PaymentMethod;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideMapper;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.services.RideUpdatePublisher;
import com.saurabh.ridebooking.strategies.RideFareCalculationStrategySelector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.GeometryFactory;
import org.mockito.ArgumentCaptor;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RideRequestOwnershipTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ignoresAnIdSentByTheClientSoExistingRequestsAreNotOverwritten() {
        RiderRepository riderRepository = mock(RiderRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        RideRequestRepository rideRequestRepository = mock(RideRequestRepository.class);
        RideFareCalculationStrategySelector fareSelector =
                mock(RideFareCalculationStrategySelector.class);
        RiderServiceImpl riderService = new RiderServiceImpl(
                riderRepository,
                userRepository,
                rideRequestRepository,
                new ModelMapper(),
                fareSelector,
                new GeometryFactory(),
                mock(RideService.class),
                mock(RatingService.class),
                mock(PaymentService.class),
                new RideMapper(new ModelMapper()),
                mock(RideUpdatePublisher.class)
        );
        User user = new User();
        user.setEmail("rider@example.com");
        Rider rider = new Rider();
        rider.setUser(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("rider@example.com", null)
        );
        when(userRepository.findByEmail("rider@example.com")).thenReturn(Optional.of(user));
        when(riderRepository.findByUser(user)).thenReturn(Optional.of(rider));
        when(fareSelector.getStrategy()).thenReturn(dto -> 100.0);
        when(rideRequestRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        RideRequestDto request = new RideRequestDto();
        request.setId(42L);
        request.setFare(1.0);
        request.setPaymentMethod(PaymentMethod.WALLET);
        request.setPickupLocation(new LocationDto(12.97, 77.59));
        request.setDropLocation(new LocationDto(12.93, 77.62));

        riderService.requestRide(request);

        ArgumentCaptor<RideRequest> saved = ArgumentCaptor.forClass(RideRequest.class);
        verify(rideRequestRepository).save(saved.capture());
        assertNull(saved.getValue().getId());
        assertSame(rider, saved.getValue().getRider());
        assertEquals(100.0, saved.getValue().getFare());
        assertEquals(PaymentMethod.WALLET, saved.getValue().getPaymentMethod());
    }
}
