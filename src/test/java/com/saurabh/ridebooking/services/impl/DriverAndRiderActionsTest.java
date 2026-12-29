package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.configs.RideRequestProperties;
import com.saurabh.ridebooking.dto.LocationDto;
import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.exceptions.ForbiddenException;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RideRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideMapper;
import com.saurabh.ridebooking.services.RideUpdatePublisher;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategySelector;
import com.saurabh.ridebooking.strategies.RideFareCalculationStrategySelector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.modelmapper.ModelMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DriverAndRiderActionsTest {

    private static final long REQUEST_ID = 8L;
    private static final long RIDE_ID = 9L;

    private final GeometryFactory geometryFactory = new GeometryFactory();

    private RideRepository rideRepository;
    private RideRequestRepository rideRequestRepository;
    private DriverServiceImpl driverService;
    private RiderServiceImpl riderService;

    private Driver driver;
    private Driver nextDriver;
    private Rider rider;

    @BeforeEach
    void setUp() {
        rideRepository = mock(RideRepository.class);
        rideRequestRepository = mock(RideRequestRepository.class);
        DriverRepository driverRepository = mock(DriverRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        RiderRepository riderRepository = mock(RiderRepository.class);
        DriverMatchingStrategySelector matching = mock(DriverMatchingStrategySelector.class);

        User user = user(1L);
        driver = driver(5L, user);
        nextDriver = driver(6L, user(2L));
        rider = new Rider();
        rider.setId(3L);
        rider.setUser(user(3L));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("me@example.com", null)
        );
        when(userRepository.findByEmail("me@example.com")).thenReturn(Optional.of(user));
        when(driverRepository.findByUserForUpdate(user)).thenReturn(Optional.of(driver));
        when(riderRepository.findByUser(user)).thenReturn(Optional.of(rider));
        when(driverRepository.lockIfAvailable(6L)).thenReturn(Optional.of(nextDriver));
        when(matching.getStrategy()).thenReturn((RideRequestDto dto) -> List.of(nextDriver));
        when(rideRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(rideRequestRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        RideServiceImpl rideService = new RideServiceImpl(
                rideRepository,
                rideRequestRepository,
                driverRepository,
                matching,
                new RideRequestProperties(Duration.ofSeconds(30), Duration.ofMinutes(5)),
                mock(RideUpdatePublisher.class)
        );
        driverService = new DriverServiceImpl(
                driverRepository,
                userRepository,
                new ModelMapper(),
                rideService,
                mock(RatingService.class),
                rideRequestRepository,
                mock(PaymentService.class),
                geometryFactory,
                new RideMapper(new ModelMapper()),
                mock(RideUpdatePublisher.class)
        );
        riderService = new RiderServiceImpl(
                riderRepository,
                userRepository,
                rideRequestRepository,
                new ModelMapper(),
                mock(RideFareCalculationStrategySelector.class),
                geometryFactory,
                rideService,
                mock(RatingService.class),
                mock(PaymentService.class),
                new RideMapper(new ModelMapper()),
                mock(RideUpdatePublisher.class)
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void decliningOffersTheRequestToTheNextDriver() {
        RideRequest request = request(RideRequestStatus.ASSIGNED, driver, Duration.ZERO);

        driverService.declineRide(REQUEST_ID);

        assertEquals(RideRequestStatus.ASSIGNED, request.getRideRequestStatus());
        assertSame(nextDriver, request.getDriver());
        assertEquals(Set.of(5L), request.getUnresponsiveDriverIds());
        assertThrows(IllegalStateException.class, () -> driverService.acceptRide(REQUEST_ID));
    }

    @Test
    void decliningPastTheWaitLimitExpiresTheRequest() {
        RideRequest request =
                request(RideRequestStatus.ASSIGNED, driver, Duration.ofMinutes(6));

        driverService.declineRide(REQUEST_ID);

        assertEquals(RideRequestStatus.EXPIRED, request.getRideRequestStatus());
        assertNull(request.getDriver());
    }

    @Test
    void cannotDeclineAnotherDriversOffer() {
        RideRequest request =
                request(RideRequestStatus.ASSIGNED, nextDriver, Duration.ZERO);

        assertThrows(ForbiddenException.class, () -> driverService.declineRide(REQUEST_ID));

        assertSame(nextDriver, request.getDriver());
    }

    @Test
    void driverCancellingFindsTheRiderAnotherDriverWithAFreshWait() {
        // Older than the wait limit, which restarts when the driver cancels.
        RideRequest request =
                request(RideRequestStatus.CONFIRMED, driver, Duration.ofMinutes(20));
        Ride ride = ride(RideStatus.CONFIRMED, driver, request);
        driver.setAvailable(false);

        RideDto result = driverService.cancelRide(RIDE_ID);

        assertEquals(RIDE_ID, result.getId());
        assertEquals(RideStatus.CANCELLED, result.getRideStatus());
        assertEquals(RideStatus.CANCELLED, ride.getRideStatus());
        assertTrue(driver.getAvailable());
        assertEquals(RideRequestStatus.ASSIGNED, request.getRideRequestStatus());
        assertSame(nextDriver, request.getDriver());
        assertEquals(Set.of(5L), request.getUnresponsiveDriverIds());
    }

    @Test
    void driverCanCancelARideCreatedBeforeRidesWereLinkedToRequests() {
        Ride ride = ride(RideStatus.CONFIRMED, driver, null);

        driverService.cancelRide(RIDE_ID);

        assertEquals(RideStatus.CANCELLED, ride.getRideStatus());
        assertTrue(driver.getAvailable());
    }

    @ParameterizedTest
    @EnumSource(value = RideStatus.class, names = "CONFIRMED", mode = EnumSource.Mode.EXCLUDE)
    void driverCannotCancelOnceTheRideHasStartedOrFinished(RideStatus status) {
        RideRequest request =
                request(RideRequestStatus.CONFIRMED, driver, Duration.ZERO);
        Ride ride = ride(status, driver, request);

        assertThrows(IllegalStateException.class, () -> driverService.cancelRide(RIDE_ID));

        assertEquals(status, ride.getRideStatus());
        assertEquals(RideRequestStatus.CONFIRMED, request.getRideRequestStatus());
    }

    @Test
    void cannotCancelAnotherDriversRide() {
        Ride ride = ride(RideStatus.CONFIRMED, nextDriver, null);

        assertThrows(ForbiddenException.class, () -> driverService.cancelRide(RIDE_ID));

        assertEquals(RideStatus.CONFIRMED, ride.getRideStatus());
    }

    @Test
    void goingOfflinePassesAnOpenOfferToTheNextDriver() {
        RideRequest request = request(RideRequestStatus.ASSIGNED, driver, Duration.ZERO);
        when(rideRequestRepository.findOfferedIds(driver)).thenReturn(List.of(REQUEST_ID));

        assertFalse(driverService.goOffline().isAvailable());

        assertFalse(driver.getAvailable());
        assertSame(nextDriver, request.getDriver());
    }

    @Test
    void goingOnlineMakesTheDriverAvailable() {
        driver.setAvailable(false);

        assertTrue(driverService.goOnline().isAvailable());

        assertTrue(driver.getAvailable());
    }

    @Test
    void availabilityCannotChangeDuringARide() {
        driver.setAvailable(false);
        when(rideRepository.existsByDriverAndRideStatusIn(eq(driver), any())).thenReturn(true);

        assertThrows(IllegalStateException.class, () -> driverService.goOnline());
        assertThrows(IllegalStateException.class, () -> driverService.goOffline());

        assertFalse(driver.getAvailable());
    }

    @Test
    void updatesTheDriversLocation() {
        driverService.updateLocation(new LocationDto(12.97, 77.59));

        assertEquals(77.59, driver.getCurrentLocation().getX());
        assertEquals(12.97, driver.getCurrentLocation().getY());
        assertEquals(4326, driver.getCurrentLocation().getSRID());
    }

    @ParameterizedTest
    @EnumSource(value = RideRequestStatus.class, names = {"PENDING", "ASSIGNED"})
    void riderCanCancelBeforeADriverAccepts(RideRequestStatus status) {
        RideRequest request = request(status, driver, Duration.ZERO);

        RideRequestDto result = riderService.cancelRideRequest(REQUEST_ID);

        assertEquals(RideRequestStatus.CANCELLED, result.getRideRequestStatus());
        assertEquals(RideRequestStatus.CANCELLED, request.getRideRequestStatus());
        assertThrows(IllegalStateException.class, () -> driverService.acceptRide(REQUEST_ID));
    }

    @ParameterizedTest
    @EnumSource(value = RideRequestStatus.class, names = {"CONFIRMED", "CANCELLED", "EXPIRED"})
    void riderCannotCancelARequestThatIsNoLongerOpen(RideRequestStatus status) {
        RideRequest request = request(status, driver, Duration.ZERO);

        assertThrows(
                IllegalStateException.class,
                () -> riderService.cancelRideRequest(REQUEST_ID)
        );

        assertEquals(status, request.getRideRequestStatus());
    }

    @Test
    void riderCannotCancelAnotherRidersRequest() {
        RideRequest request = request(RideRequestStatus.PENDING, null, Duration.ZERO);
        Rider otherRider = new Rider();
        otherRider.setId(4L);
        request.setRider(otherRider);

        assertThrows(
                ForbiddenException.class,
                () -> riderService.cancelRideRequest(REQUEST_ID)
        );

        assertEquals(RideRequestStatus.PENDING, request.getRideRequestStatus());
    }

    private RideRequest request(RideRequestStatus status, Driver offeredTo, Duration age) {
        RideRequest request = new RideRequest();
        request.setId(REQUEST_ID);
        request.setRideRequestStatus(status);
        request.setDriver(offeredTo);
        request.setRider(rider);
        request.setRequestedTime(LocalDateTime.now().minus(age));
        request.setPickupLocation(geometryFactory.createPoint(new Coordinate(77.59, 12.97)));
        request.setDropOffLocation(geometryFactory.createPoint(new Coordinate(77.60, 12.98)));
        when(rideRequestRepository.findByIdForUpdate(REQUEST_ID))
                .thenReturn(Optional.of(request));
        return request;
    }

    private Ride ride(RideStatus status, Driver rideDriver, RideRequest request) {
        Ride ride = new Ride();
        ride.setId(RIDE_ID);
        ride.setRideStatus(status);
        ride.setDriver(rideDriver);
        ride.setRider(rider);
        ride.setRideRequest(request);
        ride.setPickupLocation(geometryFactory.createPoint(new Coordinate(77.59, 12.97)));
        ride.setDropOffLocation(geometryFactory.createPoint(new Coordinate(77.60, 12.98)));
        when(rideRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));
        return ride;
    }

    private Driver driver(long id, User user) {
        Driver result = new Driver();
        result.setId(id);
        result.setUser(user);
        result.setRating(4.5);
        result.setAvailable(true);
        return result;
    }

    private User user(long id) {
        User user = new User();
        user.setId(id);
        user.setName("User " + id);
        user.setEmail("user" + id + "@example.com");
        return user;
    }
}
