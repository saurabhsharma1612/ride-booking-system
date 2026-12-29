package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.DriverOnboardingDto;
import com.saurabh.ridebooking.dto.LoginResponseDto;
import com.saurabh.ridebooking.dto.SignupDto;
import com.saurabh.ridebooking.dto.UserDto;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;
import com.saurabh.ridebooking.entities.enums.Role;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.repository.WalletRepository;
import com.saurabh.ridebooking.services.AuthService;
import com.saurabh.ridebooking.services.LoginSessionService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.security.core.context.SecurityContextHolder;
import org.locationtech.jts.geom.GeometryFactory;

import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.utils.GeometryUtils;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RiderRepository riderRepository;
    private final WalletRepository walletRepository;
    private final DriverRepository driverRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final LoginSessionService loginSessionService;
    private final GeometryFactory geometryFactory;

    public AuthServiceImpl(
            UserRepository userRepository,
            RiderRepository riderRepository,
            WalletRepository walletRepository,
            DriverRepository driverRepository,
            PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager,
            LoginSessionService loginSessionService,
            GeometryFactory geometryFactory
    ) {
        this.userRepository = userRepository;
        this.riderRepository = riderRepository;
        this.walletRepository = walletRepository;
        this.driverRepository = driverRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.loginSessionService = loginSessionService;
        this.geometryFactory = geometryFactory;
    }


    @Override
    public UserDto signup(SignupDto signupDto) {

        if (userRepository.findByEmail(signupDto.getEmail()).isPresent()) {
            throw new IllegalArgumentException("User already exists");
        }

        User user = new User();
        user.setName(signupDto.getName());
        user.setEmail(signupDto.getEmail());
        user.setPassword(passwordEncoder.encode(signupDto.getPassword()));
        user.setRoles(Set.of(Role.USER));

        User savedUser = userRepository.save(user);

        Rider rider = new Rider();
        rider.setUser(savedUser);
        rider.setRating(0.0);
        riderRepository.save(rider);

        Wallet wallet = new Wallet();
        wallet.setUser(savedUser);
        wallet.setBalance(0.0);
        walletRepository.save(wallet);

        UserDto userDto = new UserDto();
        userDto.setName(savedUser.getName());
        userDto.setEmail(savedUser.getEmail());
        userDto.setRoles(savedUser.getRoles());

        return userDto;
    }

    @Override
    @Transactional
    public DriverDto onboardNewDriver(DriverOnboardingDto onboardingDto) {

        String email = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (driverRepository.findByUser(user).isPresent()) {
            throw new IllegalStateException("Driver profile already exists");
        }

        user.setRoles(java.util.stream.Stream.concat(
                        user.getRoles().stream(),
                        java.util.stream.Stream.of(Role.DRIVER)
                )
                .collect(java.util.stream.Collectors.toSet()));
        userRepository.save(user);

        Driver driver = new Driver();
        driver.setUser(user);
        driver.setRating(0.0);
        driver.setAvailable(true);
        driver.setCurrentLocation(GeometryUtils.toPoint(
                onboardingDto.getCurrentLocation(), geometryFactory
        ));

        Driver savedDriver = driverRepository.save(driver);

        DriverDto driverDto = new DriverDto();
        driverDto.setRating(savedDriver.getRating());
        driverDto.setAvailable(savedDriver.getAvailable());
        driverDto.setUser(new UserDto(
                user.getName(), user.getEmail(), user.getRoles()
        ));
        return driverDto;
    }

    @Override
    public LoginResponseDto login(String email, String password) {

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                email,
                                password
                        )
                );

        User user = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return loginSessionService.start(user);
    }

}
