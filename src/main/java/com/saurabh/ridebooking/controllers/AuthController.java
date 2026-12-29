package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.dto.LoginRequestDto;
import com.saurabh.ridebooking.dto.LoginResponseDto;
import com.saurabh.ridebooking.dto.RefreshTokenDto;
import com.saurabh.ridebooking.dto.SignupDto;
import com.saurabh.ridebooking.dto.UserDto;
import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.DriverOnboardingDto;
import com.saurabh.ridebooking.services.AuthService;
import com.saurabh.ridebooking.services.LoginSessionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginSessionService loginSessionService;

    public AuthController(
            AuthService authService,
            LoginSessionService loginSessionService
    ) {
        this.authService = authService;
        this.loginSessionService = loginSessionService;
    }

    @PostMapping("/signup")
    public ResponseEntity<UserDto> signup(@RequestBody @Valid SignupDto signupDto) {
        UserDto userDto = authService.signup(signupDto);
        return ResponseEntity.status(HttpStatus.CREATED).body(userDto);
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDto> login(
            @RequestBody LoginRequestDto loginRequestDto
    ) {
        return ResponseEntity.ok(
                authService.login(
                        loginRequestDto.getEmail(),
                        loginRequestDto.getPassword()
                )
        );
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponseDto> refresh(
            @RequestBody @Valid RefreshTokenDto refreshTokenDto
    ) {

        return ResponseEntity.ok(
                loginSessionService.refresh(refreshTokenDto.getRefreshToken())
        );
    }

    // Takes the refresh token, so that it also works once the access token has
    // expired.
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestBody @Valid RefreshTokenDto refreshTokenDto
    ) {

        loginSessionService.logout(refreshTokenDto.getRefreshToken());

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/driver/onboard")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<DriverDto> onboardDriver(
            @RequestBody @Valid DriverOnboardingDto onboardingDto
    ) {

        return ResponseEntity.status(HttpStatus.CREATED).body(
                authService.onboardNewDriver(onboardingDto)
        );
    }
}
