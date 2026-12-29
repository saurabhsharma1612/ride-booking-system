package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideMapper;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.services.RideUpdatePublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DriverAcceptanceTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void assignedDriverCanAcceptTheirRideRequest() {
        DriverRepository driverRepository = mock(DriverRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        RideRequestRepository rideRequestRepository = mock(RideRequestRepository.class);
        RideService rideService = mock(RideService.class);
        DriverServiceImpl driverService = new DriverServiceImpl(
                driverRepository,
                userRepository,
                new ModelMapper(),
                rideService,
                mock(RatingService.class),
                rideRequestRepository,
                mock(PaymentService.class),
                new GeometryFactory(),
                new RideMapper(new ModelMapper()),
                mock(RideUpdatePublisher.class)
        );

        User user = new User();
        user.setEmail("driver@example.com");
        Driver driver = new Driver();
        driver.setId(5L);
        driver.setUser(user);
        RideRequest request = new RideRequest();
        request.setId(8L);
        request.setDriver(driver);
        request.setRideRequestStatus(RideRequestStatus.ASSIGNED);
        Ride ride = new Ride();
        GeometryFactory geometryFactory = new GeometryFactory();
        ride.setPickupLocation(geometryFactory.createPoint(new Coordinate(77.59, 12.97)));
        ride.setDropOffLocation(geometryFactory.createPoint(new Coordinate(77.60, 12.98)));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("driver@example.com", null)
        );
        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(user));
        when(driverRepository.findByUserForUpdate(user)).thenReturn(Optional.of(driver));
        when(rideRequestRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(request));
        when(rideService.createNewRide(request, driver)).thenReturn(ride);

        assertNotNull(driverService.acceptRide(8L));

        verify(rideService).createNewRide(request, driver);
    }

    @Test
    void driverCannotAcceptAfterTheirOfferTimedOut() {
        DriverRepository driverRepository = mock(DriverRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        RideRequestRepository rideRequestRepository = mock(RideRequestRepository.class);
        RideService rideService = mock(RideService.class);
        DriverServiceImpl driverService = new DriverServiceImpl(
                driverRepository,
                userRepository,
                new ModelMapper(),
                rideService,
                mock(RatingService.class),
                rideRequestRepository,
                mock(PaymentService.class),
                new GeometryFactory(),
                new RideMapper(new ModelMapper()),
                mock(RideUpdatePublisher.class)
        );

        User user = new User();
        Driver driver = new Driver();
        driver.setId(5L);
        RideRequest request = new RideRequest();
        request.setRideRequestStatus(RideRequestStatus.PENDING);
        request.getUnresponsiveDriverIds().add(5L);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("driver@example.com", null)
        );
        when(userRepository.findByEmail("driver@example.com")).thenReturn(Optional.of(user));
        when(driverRepository.findByUserForUpdate(user)).thenReturn(Optional.of(driver));
        when(rideRequestRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(request));

        assertThrows(IllegalStateException.class, () -> driverService.acceptRide(8L));

        verifyNoInteractions(rideService);
    }
}
