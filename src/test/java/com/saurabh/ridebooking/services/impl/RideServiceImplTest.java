package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.Driver;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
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
}
