package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.configs.RideRequestProperties;
import com.saurabh.ridebooking.controllers.DriverController;
import com.saurabh.ridebooking.controllers.RiderController;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.exceptions.GlobalExceptionHandler;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RideRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideMapper;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.services.RideUpdatePublisher;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategySelector;
import com.saurabh.ridebooking.strategies.RideFareCalculationStrategySelector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RideOtpTest {

    private static final String OTP = "482913";
    private static final String RIGHT = "{\"otp\":\"" + OTP + "\"}";
    private static final String WRONG = "{\"otp\":\"111111\"}";

    private final RideRepository rideRepository = mock(RideRepository.class);
    private final DriverRepository driverRepository = mock(DriverRepository.class);
    private final Ride ride = new Ride();
    private final Driver driver = new Driver();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setEmail("user@example.com");
        driver.setId(5L);
        driver.setUser(user);
        Rider rider = new Rider();
        rider.setId(6L);
        rider.setUser(user);

        GeometryFactory geometryFactory = new GeometryFactory();
        ride.setId(9L);
        ride.setOtp(OTP);
        ride.setRideStatus(RideStatus.CONFIRMED);
        ride.setDriver(driver);
        ride.setRider(rider);
        ride.setPickupLocation(geometryFactory.createPoint(new Coordinate(77.59, 12.97)));
        ride.setDropOffLocation(geometryFactory.createPoint(new Coordinate(77.60, 12.98)));

        UserRepository userRepository = mock(UserRepository.class);
        RiderRepository riderRepository = mock(RiderRepository.class);
        RideRequestRepository rideRequestRepository = mock(RideRequestRepository.class);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(driverRepository.findByUser(user)).thenReturn(Optional.of(driver));
        when(driverRepository.findByUserForUpdate(user)).thenReturn(Optional.of(driver));
        when(riderRepository.findByUser(user)).thenReturn(Optional.of(rider));
        when(rideRepository.findById(9L)).thenReturn(Optional.of(ride));
        when(rideRepository.save(ride)).thenReturn(ride);
        when(rideRepository.findByRider(any(), any())).thenReturn(new PageImpl<>(List.of(ride)));
        when(rideRepository.findByDriver(any(), any())).thenReturn(new PageImpl<>(List.of(ride)));

        RideService rideService = new RideServiceImpl(
                rideRepository,
                rideRequestRepository,
                driverRepository,
                mock(DriverMatchingStrategySelector.class),
                mock(RideRequestProperties.class),
                mock(RideUpdatePublisher.class)
        );
        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new DriverController(new DriverServiceImpl(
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
                        )),
                        new RiderController(new RiderServiceImpl(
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
                        ))
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user@example.com", null)
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theRightCodeStartsTheRide() throws Exception {
        start("{\"otp\":\"" + OTP + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rideStatus").value("ONGOING"))
                .andExpect(content().string(not(containsString(OTP))));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{}",
            "{\"otp\":\"\"}",
            "{\"otp\":\"12345\"}"
    })
    void aMissingOrMalformedCodeDoesNotStartTheRideOrCountAsAnAttempt(String body) throws Exception {
        start(body).andExpect(status().isBadRequest());

        assertEquals(RideStatus.CONFIRMED, ride.getRideStatus());
        assertNull(ride.getStartedAt());
        assertEquals(0, ride.getWrongOtpAttempts());
        verify(rideRepository, never()).save(any());
    }

    @Test
    void aWrongCodeIsCountedAndTheRightOneStillWorksAfterFour() throws Exception {
        for (int attemptsLeft = 4; attemptsLeft >= 1; attemptsLeft--) {
            start(WRONG)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message")
                            .value("Incorrect OTP. Attempts left: " + attemptsLeft));
        }
        assertEquals(RideStatus.CONFIRMED, ride.getRideStatus());

        start(RIGHT).andExpect(status().isOk());
    }

    @Test
    void evenTheRightCodeIsRefusedAfterFiveWrongOnes() throws Exception {
        for (int i = 0; i < 5; i++) {
            start(WRONG).andExpect(status().isBadRequest());
        }

        start(RIGHT).andExpect(status().isConflict());

        assertEquals(RideStatus.CONFIRMED, ride.getRideStatus());
        assertEquals(5, ride.getWrongOtpAttempts());
    }

    @Test
    void aLockedRideCanStillBeCancelled() throws Exception {
        ride.setWrongOtpAttempts(5);

        mockMvc.perform(put("/driver/rides/9/cancel")).andExpect(status().isOk());

        assertEquals(RideStatus.CANCELLED, ride.getRideStatus());
    }

    @ParameterizedTest
    @EnumSource(value = RideStatus.class, names = "CONFIRMED", mode = EnumSource.Mode.EXCLUDE)
    void wrongCodesAreNotCountedOnceTheRideIsNoLongerWaiting(RideStatus rideStatus) throws Exception {
        ride.setRideStatus(rideStatus);

        start(WRONG).andExpect(status().isConflict());

        assertEquals(0, ride.getWrongOtpAttempts());
    }

    @Test
    void anotherDriverCannotStartTheRideEvenWithTheRightCode() throws Exception {
        Driver assignedDriver = new Driver();
        assignedDriver.setId(77L);
        ride.setDriver(assignedDriver);

        start("{\"otp\":\"" + OTP + "\"}").andExpect(status().isForbidden());

        assertEquals(RideStatus.CONFIRMED, ride.getRideStatus());
    }

    @Test
    void theRiderSeesTheCodeWhileWaitingForTheRideToStart() throws Exception {
        mockMvc.perform(get("/rider/rides"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].otp").value(OTP));
    }

    @ParameterizedTest
    @EnumSource(value = RideStatus.class, names = "CONFIRMED", mode = EnumSource.Mode.EXCLUDE)
    void theCodeIsHiddenOnceTheRideIsNoLongerWaiting(RideStatus rideStatus) throws Exception {
        ride.setRideStatus(rideStatus);

        mockMvc.perform(get("/rider/rides"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(OTP))));
    }

    @Test
    void theDriverNeverSeesTheCode() throws Exception {
        mockMvc.perform(get("/driver/rides"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(9))
                .andExpect(content().string(not(containsString(OTP))));
    }

    private ResultActions start(String body) throws Exception {
        return mockMvc.perform(put("/driver/rides/9/start")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
