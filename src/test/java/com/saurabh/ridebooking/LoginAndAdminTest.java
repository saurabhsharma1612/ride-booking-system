package com.saurabh.ridebooking;

import com.saurabh.ridebooking.dto.LoginResponseDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.LoginSession;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.LoginSessionRepository;
import com.saurabh.ridebooking.repository.RideRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.utils.GeometryUtils;
import com.saurabh.ridebooking.dto.LocationDto;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.GeometryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Goes through the whole app with the dev profile's accounts. Nothing is kept. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class LoginAndAdminTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private LoginSessionRepository loginSessionRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RiderRepository riderRepository;
    @Autowired
    private DriverRepository driverRepository;
    @Autowired
    private RideRepository rideRepository;

    private final ObjectMapper json = new ObjectMapper();
    private LoginResponseDto login;

    @BeforeEach
    void logIn() throws Exception {
        login = logIn("rider.test@example.com", "Rider@123");
    }

    @Test
    void aRefreshTokenIsExchangedForNewTokens() throws Exception {
        LoginResponseDto refreshed = tokens(refresh(login.getRefreshToken()));

        assertNotEquals(login.getRefreshToken(), refreshed.getRefreshToken());
        getAs(refreshed, "/rider/profile").andExpect(status().isOk());
        tokens(refresh(refreshed.getRefreshToken()));
    }

    @Test
    void theLastTokenStillWorksInCaseTheAnswerWasLost() throws Exception {
        tokens(refresh(login.getRefreshToken()));
        tokens(refresh(login.getRefreshToken()));
    }

    @Test
    void aCopiedTokenEndsTheLogin() throws Exception {
        LoginResponseDto second = tokens(refresh(login.getRefreshToken()));
        LoginResponseDto third = tokens(refresh(second.getRefreshToken()));

        refresh(login.getRefreshToken()).andExpect(status().isUnauthorized());

        refresh(third.getRefreshToken()).andExpect(status().isUnauthorized());
        getAs(third, "/rider/profile").andExpect(status().isForbidden());
    }

    @Test
    void loggingOutStopsBothTokensOfThatLoginOnly() throws Exception {
        LoginResponseDto otherPhone = logIn("rider.test@example.com", "Rider@123");

        logOut(login.getRefreshToken());

        getAs(login, "/rider/profile")
                .andExpect(status().isForbidden())
                .andExpect(content().string(""));
        refresh(login.getRefreshToken())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Your login has expired. Log in again."));
        getAs(otherPhone, "/rider/profile").andExpect(status().isOk());
        // Again, as an app does when it didn't hear the first answer
        logOut(login.getRefreshToken());
    }

    @Test
    void loggingOutNeedsTheSecret() throws Exception {
        logOut(login.getRefreshToken().split("\\.")[0] + ".guess");

        getAs(login, "/rider/profile").andExpect(status().isOk());
    }

    @Test
    void anUnusedLoginExpires() throws Exception {
        UUID id = UUID.fromString(login.getRefreshToken().split("\\.")[0]);
        LoginSession session = loginSessionRepository.findById(id).orElseThrow();
        assertFalse(login.getRefreshToken().contains(session.getRefreshTokenHash()));
        session.setExpiresAt(Instant.now().minusSeconds(1));

        refresh(login.getRefreshToken()).andExpect(status().isUnauthorized());
        assertTrue(loginSessionRepository.findById(id).isEmpty());
    }

    @Test
    void brokenRefreshTokensAreRefused() throws Exception {
        refresh("nonsense").andExpect(status().isUnauthorized());
        refresh(UUID.randomUUID() + ".secret").andExpect(status().isUnauthorized());
        refresh("").andExpect(status().isBadRequest());
        logOut("nonsense");
    }

    @Test
    void onlyAdminsSeeTheAdminPages() throws Exception {
        LoginResponseDto driver = logIn("driver.test@example.com", "Driver@123");
        for (String path : new String[]{
                "/admin/users", "/admin/users/1", "/admin/rides", "/admin/rides/1"
        }) {
            mockMvc.perform(get(path)).andExpect(status().isForbidden());
            getAs(login, path).andExpect(status().isForbidden());
            getAs(driver, path).andExpect(status().isForbidden());
        }
    }

    @Test
    void adminsFindUsers() throws Exception {
        LoginResponseDto admin = logInAdmin();
        User rider = userRepository.findByEmail("rider.test@example.com").orElseThrow();

        getAs(admin, "/admin/users?size=1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(content().string(not(containsString("password"))));
        getAs(admin, "/admin/users?search=RIDER.test@")
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(rider.getId()))
                .andExpect(jsonPath("$.content[0].roles[0]").value("USER"));
        getAs(admin, "/admin/users?search=test admin&role=ADMIN")
                .andExpect(jsonPath("$.totalElements").value(1));
        getAs(admin, "/admin/users?search=rider.test@&role=DRIVER")
                .andExpect(jsonPath("$.totalElements").value(0));
        // Not a wildcard
        getAs(admin, "/admin/users?search=%25")
                .andExpect(jsonPath("$.totalElements").value(0));

        getAs(admin, "/admin/users/" + rider.getId())
                .andExpect(jsonPath("$.riderRating").value(0.0))
                .andExpect(jsonPath("$.driverRating").isEmpty())
                .andExpect(jsonPath("$.walletBalance").value(1000.0));
        getAs(admin, "/admin/users/0").andExpect(status().isNotFound());
        getAs(admin, "/admin/users?role=BOSS").andExpect(status().isBadRequest());
        getAs(admin, "/admin/users?size=101").andExpect(status().isBadRequest());
    }

    @Test
    void adminsFindRidesWithoutTheOtp() throws Exception {
        LoginResponseDto admin = logInAdmin();
        User rider = userRepository.findByEmail("rider.test@example.com").orElseThrow();
        User driverUser = userRepository.findByEmail("driver.test@example.com").orElseThrow();
        Driver driver = driverRepository.findByUser(driverUser).orElseThrow();
        long ridesBefore = rideRepository.count();
        Ride older = saveRide(rider, driver, RideStatus.CONFIRMED);
        Ride newer = saveRide(rider, null, RideStatus.CANCELLED);

        getAs(admin, "/admin/rides")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(ridesBefore + 2))
                .andExpect(jsonPath("$.content[0].id").value(newer.getId()))
                .andExpect(jsonPath("$.content[1].id").value(older.getId()))
                .andExpect(jsonPath("$.content[1].driver.user.email").value("driver.test@example.com"))
                .andExpect(content().string(not(containsString("otp"))))
                .andExpect(content().string(not(containsString("918273"))));
        getAs(admin, "/admin/rides?status=CONFIRMED&userId=" + driverUser.getId())
                .andExpect(jsonPath("$.content[0].id").value(older.getId()));
        getAs(admin, "/admin/rides?userId=" + rider.getId())
                .andExpect(jsonPath("$.content[0].id").value(newer.getId()));
        getAs(admin, "/admin/rides?userId=0")
                .andExpect(jsonPath("$.totalElements").value(0));
        getAs(admin, "/admin/rides/" + older.getId())
                .andExpect(jsonPath("$.rideStatus").value("CONFIRMED"))
                .andExpect(content().string(not(containsString("918273"))));
        getAs(admin, "/admin/rides/0").andExpect(status().isNotFound());
    }

    private Ride saveRide(User rider, Driver driver, RideStatus status) {
        LocationDto place = new LocationDto();
        place.setLatitude(12.97);
        place.setLongitude(77.59);
        Ride ride = new Ride();
        ride.setRider(riderRepository.findByUser(rider).orElseThrow());
        ride.setDriver(driver);
        ride.setRideStatus(status);
        ride.setOtp("918273");
        ride.setPickupLocation(GeometryUtils.toPoint(place, new GeometryFactory()));
        ride.setDropOffLocation(GeometryUtils.toPoint(place, new GeometryFactory()));
        return rideRepository.save(ride);
    }

    private LoginResponseDto logInAdmin() throws Exception {
        return logIn("admin.test@example.com", "Admin@123");
    }

    private LoginResponseDto logIn(String email, String password) throws Exception {
        return tokens(send("/auth/login", Map.of("email", email, "password", password)));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return send("/auth/refresh", Map.of("refreshToken", refreshToken));
    }

    private void logOut(String refreshToken) throws Exception {
        send("/auth/logout", Map.of("refreshToken", refreshToken))
                .andExpect(status().isNoContent());
    }

    private ResultActions send(String path, Object body) throws Exception {
        ResultActions result = mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
        // Each request sees what the one before it saved, as with real ones
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private LoginResponseDto tokens(ResultActions result) throws Exception {
        return json.readValue(
                result.andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString(),
                LoginResponseDto.class
        );
    }

    private ResultActions getAs(LoginResponseDto login, String path) throws Exception {
        return mockMvc.perform(get(path)
                .header("Authorization", "Bearer " + login.getAccessToken()));
    }
}
