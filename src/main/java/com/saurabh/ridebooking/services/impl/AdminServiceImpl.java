package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.AdminUserDetailsDto;
import com.saurabh.ridebooking.dto.AdminUserDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.Wallet;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.entities.enums.Role;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RideRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.repository.WalletRepository;
import com.saurabh.ridebooking.services.AdminService;
import com.saurabh.ridebooking.services.RideMapper;
import com.saurabh.ridebooking.utils.PaginationUtils;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class AdminServiceImpl implements AdminService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "id");

    private final UserRepository userRepository;
    private final RiderRepository riderRepository;
    private final DriverRepository driverRepository;
    private final WalletRepository walletRepository;
    private final RideRepository rideRepository;
    private final RideMapper rideMapper;

    public AdminServiceImpl(
            UserRepository userRepository,
            RiderRepository riderRepository,
            DriverRepository driverRepository,
            WalletRepository walletRepository,
            RideRepository rideRepository,
            RideMapper rideMapper
    ) {
        this.userRepository = userRepository;
        this.riderRepository = riderRepository;
        this.driverRepository = driverRepository;
        this.walletRepository = walletRepository;
        this.rideRepository = rideRepository;
        this.rideMapper = rideMapper;
    }

    @Override
    public PageResponseDto<AdminUserDto> getUsers(
            String search, Role role, int page, int size
    ) {

        return PageResponseDto.from(
                userRepository.search(
                        search.trim(),
                        role,
                        PaginationUtils.createPageRequest(page, size)
                                .withSort(NEWEST_FIRST)
                ).map(user -> new AdminUserDto(
                        user.getId(),
                        user.getName(),
                        user.getEmail(),
                        user.getRoles()
                ))
        );
    }

    @Override
    public AdminUserDetailsDto getUser(long userId) {

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Optional<Rider> rider = riderRepository.findByUser(user);
        Optional<Driver> driver = driverRepository.findByUser(user);

        return new AdminUserDetailsDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRoles(),
                rider.map(Rider::getRating).orElse(null),
                driver.map(Driver::getRating).orElse(null),
                driver.map(Driver::getAvailable).orElse(null),
                walletRepository.findByUser(user).map(Wallet::getBalance).orElse(null)
        );
    }

    @Override
    public PageResponseDto<RideDto> getRides(
            RideStatus status, Long userId, int page, int size
    ) {

        // The driver's view of a ride, because it leaves out the rider's OTP.
        return PageResponseDto.from(
                rideRepository.search(
                        status,
                        userId,
                        PaginationUtils.createPageRequest(page, size)
                                .withSort(NEWEST_FIRST)
                ).map(rideMapper::toDriverRideDto)
        );
    }

    @Override
    public RideDto getRide(long rideId) {

        return rideRepository.findById(rideId)
                .map(rideMapper::toDriverRideDto)
                .orElseThrow(() -> new ResourceNotFoundException("Ride not found"));
    }
}
