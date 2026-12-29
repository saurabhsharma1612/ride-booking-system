package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.DriverOnboardingDto;
import com.saurabh.ridebooking.dto.LoginResponseDto;
import com.saurabh.ridebooking.dto.SignupDto;
import com.saurabh.ridebooking.dto.UserDto;

public interface AuthService {

    LoginResponseDto login(String email, String password);

    UserDto signup(SignupDto signupDto);

    DriverDto onboardNewDriver(DriverOnboardingDto onboardingDto);
}
