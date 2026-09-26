package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.dto.LoginRequestDto;
import com.saurabh.ridebooking.dto.LoginResponseDto;
import com.saurabh.ridebooking.dto.SignupDto;
import com.saurabh.ridebooking.dto.UserDto;
import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.DriverOnboardingDto;
import com.saurabh.ridebooking.services.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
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
        String accessToken = authService.login(
                loginRequestDto.getEmail(),
                loginRequestDto.getPassword()
        );

        return ResponseEntity.ok(
                new LoginResponseDto(accessToken)
        );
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
