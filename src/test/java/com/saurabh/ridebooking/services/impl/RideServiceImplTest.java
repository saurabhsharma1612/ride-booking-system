package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RideRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategy;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategySelector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.any;

class RideServiceImplTest {

    private RideRepository rideRepository;
    private RideRequestRepository rideRequestRepository;
    private DriverMatchingStrategySelector driverMatchingStrategySelector;
    private RideServiceImpl rideService;

    @BeforeEach
    void setUp() {
        rideRepository = mock(RideRepository.class);
        rideRequestRepository = mock(RideRequestRepository.class);
        driverMatchingStrategySelector =
                mock(DriverMatchingStrategySelector.class);

        rideService = new RideServiceImpl(
                rideRepository,
                rideRequestRepository,
                mock(DriverRepository.class),
                driverMatchingStrategySelector
        );
    }


    @Test
    void startsAConfirmedRideAndRecordsTheStartTime() {
        Ride ride = new Ride();
        ride.setRideStatus(RideStatus.CONFIRMED);
        when(rideRepository.save(ride)).thenReturn(ride);

        Ride updatedRide = rideService.updateRideStatus(ride, RideStatus.ONGOING);

        assertEquals(RideStatus.ONGOING, updatedRide.getRideStatus());
        assertNotNull(updatedRide.getStartedAt());
        verify(rideRepository).save(ride);
    }

    @Test
    void rejectsAnInvalidRideStateTransitionWithoutPersistingIt() {
        Ride ride = new Ride();
        ride.setRideStatus(RideStatus.ONGOING);

        assertThrows(
                IllegalStateException.class,
                () -> rideService.updateRideStatus(ride, RideStatus.CANCELLED)
        );

        assertEquals(RideStatus.ONGOING, ride.getRideStatus());
        verifyNoInteractions(rideRepository);
    }

    @Test
    void assignsTheNearestDriverWithoutCreatingARideBeforeAcceptance() {
        RideRequest request = new RideRequest();
        request.setId(12L);
        request.setRideRequestStatus(RideRequestStatus.PENDING);
        Driver driver = new Driver();
        driver.setId(7L);
        RideRequestDto requestDto = new RideRequestDto();
        requestDto.setId(12L);

        when(rideRequestRepository.findById(12L)).thenReturn(java.util.Optional.of(request));
        when(driverMatchingStrategySelector.getStrategy())
                .thenReturn(
                        (RideRequestDto dto) -> java.util.List.of(driver)
                );
        when(rideRequestRepository.save(request)).thenReturn(request);

        RideRequest assignedRequest = rideService.matchWithDrivers(requestDto);

        assertEquals(RideRequestStatus.ASSIGNED, assignedRequest.getRideRequestStatus());
        assertEquals(driver, assignedRequest.getDriver());
        verify(rideRequestRepository).save(request);
        verifyNoInteractions(rideRepository);
    }

    @Test
    void skipsTheRidersOwnDriverProfileWhenMatching() {
        User riderUser = user(1L);
        Rider rider = new Rider();
        rider.setUser(riderUser);
        RideRequest request = new RideRequest();
        request.setRider(rider);
        request.setRideRequestStatus(RideRequestStatus.PENDING);
        Driver ownProfile = new Driver();
        ownProfile.setUser(riderUser);
        Driver otherDriver = new Driver();
        otherDriver.setUser(user(2L));
        RideRequestDto requestDto = new RideRequestDto();
        requestDto.setId(12L);

        when(rideRequestRepository.findById(12L)).thenReturn(java.util.Optional.of(request));
        when(driverMatchingStrategySelector.getStrategy())
                .thenReturn((RideRequestDto dto) -> java.util.List.of(ownProfile, otherDriver));
        when(rideRequestRepository.save(request)).thenReturn(request);

        assertSame(otherDriver, rideService.matchWithDrivers(requestDto).getDriver());
    }

    @Test
    void rejectsASecondRideWhileTheDriverHasAnActiveOne() {
        Driver driver = new Driver();
        RideRequest request = new RideRequest();
        request.setRideRequestStatus(RideRequestStatus.ASSIGNED);
        when(rideRepository.existsByDriverAndRideStatusIn(
                driver,
                java.util.Set.of(RideStatus.CONFIRMED, RideStatus.ONGOING)
        )).thenReturn(true);

        assertThrows(
                IllegalStateException.class,
                () -> rideService.createNewRide(request, driver)
        );

        assertEquals(RideRequestStatus.ASSIGNED, request.getRideRequestStatus());
        verify(rideRepository, never()).save(any());
    }

    private User user(long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
