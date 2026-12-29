package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.configs.RideRequestProperties;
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
import com.saurabh.ridebooking.services.RideUpdatePublisher;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategy;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategySelector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    private DriverRepository driverRepository;
    private DriverMatchingStrategySelector driverMatchingStrategySelector;
    private RideServiceImpl rideService;

    @BeforeEach
    void setUp() {
        rideRepository = mock(RideRepository.class);
        rideRequestRepository = mock(RideRequestRepository.class);
        driverRepository = mock(DriverRepository.class);
        driverMatchingStrategySelector =
                mock(DriverMatchingStrategySelector.class);

        rideService = new RideServiceImpl(
                rideRepository,
                rideRequestRepository,
                driverRepository,
                driverMatchingStrategySelector,
                new RideRequestProperties(
                        Duration.ofSeconds(30),
                        Duration.ofMinutes(5)
                ),
                mock(RideUpdatePublisher.class)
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
        RideRequest request = request(RideRequestStatus.PENDING, Duration.ZERO);
        Driver driver = availableDriver(7L);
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
        assertNotNull(assignedRequest.getOfferedAt());
        verify(rideRequestRepository).save(request);
        verifyNoInteractions(rideRepository);
    }

    @Test
    void skipsADriverWhoAlreadyHasAnOpenOffer() {
        RideRequest request = request(RideRequestStatus.PENDING, Duration.ZERO);
        Driver busyDriver = availableDriver(1L);
        Driver freeDriver = availableDriver(2L);
        when(rideRequestRepository.existsByDriverAndRideRequestStatus(
                busyDriver,
                RideRequestStatus.ASSIGNED
        )).thenReturn(true);
        matching(busyDriver, freeDriver);

        rideService.handleUnansweredRequest(12L);

        assertSame(freeDriver, request.getDriver());
    }

    @Test
    void skipsADriverWhoIsTakenBeforeTheOfferIsMade() {
        RideRequest request = request(RideRequestStatus.PENDING, Duration.ZERO);
        Driver takenDriver = new Driver();
        takenDriver.setId(1L);
        Driver freeDriver = availableDriver(2L);
        matching(takenDriver, freeDriver);

        rideService.handleUnansweredRequest(12L);

        assertSame(freeDriver, request.getDriver());
    }

    @Test
    void movesToAnotherDriverWhenTheOfferTimesOut() {
        RideRequest request = request(RideRequestStatus.ASSIGNED, Duration.ofSeconds(40));
        request.setDriver(availableDriver(1L));
        request.setOfferedAt(LocalDateTime.now().minusSeconds(31));
        Driver nextDriver = availableDriver(2L);
        matching(nextDriver);

        rideService.handleUnansweredRequest(12L);

        assertEquals(RideRequestStatus.ASSIGNED, request.getRideRequestStatus());
        assertSame(nextDriver, request.getDriver());
        assertEquals(Set.of(1L), request.getUnresponsiveDriverIds());
    }

    @Test
    void waitsForAnotherDriverWhenNoneIsFreeAfterATimeout() {
        RideRequest request = request(RideRequestStatus.ASSIGNED, Duration.ofSeconds(40));
        request.setDriver(availableDriver(1L));
        request.setOfferedAt(LocalDateTime.now().minusSeconds(31));
        matching();

        rideService.handleUnansweredRequest(12L);

        assertEquals(RideRequestStatus.PENDING, request.getRideRequestStatus());
        assertNull(request.getDriver());
    }

    @Test
    void leavesAnOfferAloneWhileTheDriverStillHasTimeEvenPastTheWaitLimit() {
        RideRequest request = request(RideRequestStatus.ASSIGNED, Duration.ofMinutes(6));
        Driver driver = availableDriver(1L);
        request.setDriver(driver);
        request.setOfferedAt(LocalDateTime.now().minusSeconds(10));

        rideService.handleUnansweredRequest(12L);

        assertEquals(RideRequestStatus.ASSIGNED, request.getRideRequestStatus());
        assertSame(driver, request.getDriver());
    }

    @Test
    void expiresARequestThatHasWaitedTooLong() {
        RideRequest request = request(RideRequestStatus.PENDING, Duration.ofMinutes(5));

        rideService.handleUnansweredRequest(12L);

        assertEquals(RideRequestStatus.EXPIRED, request.getRideRequestStatus());
        verifyNoInteractions(driverMatchingStrategySelector);
    }

    @Test
    void leavesAnAcceptedRequestAlone() {
        RideRequest request = request(RideRequestStatus.CONFIRMED, Duration.ofMinutes(10));

        rideService.handleUnansweredRequest(12L);

        assertEquals(RideRequestStatus.CONFIRMED, request.getRideRequestStatus());
        verify(rideRequestRepository, never()).save(any());
    }

    @Test
    void skipsTheRidersOwnDriverProfileWhenMatching() {
        User riderUser = user(1L);
        Rider rider = new Rider();
        rider.setUser(riderUser);
        RideRequest request = request(RideRequestStatus.PENDING, Duration.ZERO);
        request.setRider(rider);
        Driver ownProfile = availableDriver(1L);
        ownProfile.setUser(riderUser);
        Driver otherDriver = availableDriver(2L);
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

    private RideRequest request(RideRequestStatus status, Duration age) {
        RideRequest request = new RideRequest();
        request.setId(12L);
        request.setRideRequestStatus(status);
        request.setRequestedTime(LocalDateTime.now().minus(age));
        request.setPickupLocation(
                new GeometryFactory().createPoint(new Coordinate(77.59, 12.97))
        );
        when(rideRequestRepository.findByIdForUpdateSkipLocked(12L))
                .thenReturn(Optional.of(request));
        return request;
    }

    private Driver availableDriver(long id) {
        Driver driver = new Driver();
        driver.setId(id);
        when(driverRepository.lockIfAvailable(id)).thenReturn(Optional.of(driver));
        return driver;
    }

    private void matching(Driver... drivers) {
        when(driverMatchingStrategySelector.getStrategy())
                .thenReturn((RideRequestDto dto) -> List.of(drivers));
    }

    private User user(long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
