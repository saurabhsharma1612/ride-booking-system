package com.saurabh.ridebooking.exceptions;

import com.saurabh.ridebooking.controllers.AuthController;
import com.saurabh.ridebooking.controllers.RiderController;
import com.saurabh.ridebooking.services.AuthService;
import com.saurabh.ridebooking.services.LoginSessionService;
import com.saurabh.ridebooking.services.RiderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiErrorStatusTest {

    private AuthService authService;
    private RiderService riderService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        riderService = mock(RiderService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new AuthController(authService, mock(LoginSessionService.class)),
                        new RiderController(riderService)
                )
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"A\",\"password\":\"password1\"}",
            "{\"name\":\"A\",\"email\":\"a@example.com\"}",
            "{\"name\":\"A\",\"email\":\"not-an-email\",\"password\":\"password1\"}",
            "{\"name\":\"A\",\"email\":\"a@example.com\",\"password\":\"short\"}",
            "{"
    })
    void rejectsInvalidSignups(String body) throws Exception {
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void acceptsAValidSignup() throws Exception {
        mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"email\":\"a@example.com\",\"password\":\"password1\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void wrongPasswordIsUnauthorized() throws Exception {
        when(authService.login(any(), any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingRoleIsForbidden() throws Exception {
        when(riderService.getMyProfile())
                .thenThrow(new AccessDeniedException("Access Denied"));

        mockMvc.perform(get("/rider/profile"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"pickupLocation\":{\"latitude\":12.97,\"longitude\":77.59}}",
            "{\"dropLocation\":{\"latitude\":12.97,\"longitude\":77.59}}",
            "{\"pickupLocation\":{\"latitude\":91,\"longitude\":77.59},"
                    + "\"dropLocation\":{\"latitude\":12.97,\"longitude\":77.59}}"
    })
    void rejectsAnEstimateWithoutAValidRoute(String body) throws Exception {
        mockMvc.perform(post("/rider/ride/estimate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(riderService);
    }

    @Test
    void requestMistakesKeepTheirOwnStatus() throws Exception {
        mockMvc.perform(put("/rider/rides/abc/cancel"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/rider/rides/1/rate-driver"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/rider/rides/1/cancel"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void unexpectedFailuresStillReturnServerError() throws Exception {
        when(riderService.getMyProfile()).thenThrow(new RuntimeException("boom"));

        mockMvc.perform(get("/rider/profile"))
                .andExpect(status().isInternalServerError());
    }
}
