package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.dto.RiderDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.exceptions.ForbiddenException;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.services.DriverService;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.utils.GeometryUtils;
import org.modelmapper.ModelMapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.saurabh.ridebooking.utils.PaginationUtils;

import java.util.List;

@Service
public class DriverServiceImpl implements DriverService {

    private final DriverRepository driverRepository;
    private final UserRepository userRepository;
    private final ModelMapper modelMapper;
    private final RideService rideService;
    private final RatingService ratingService;
    private final RideRequestRepository rideRequestRepository;
    private final PaymentService paymentService;

    public DriverServiceImpl(
            DriverRepository driverRepository,
            UserRepository userRepository,
            ModelMapper modelMapper,
            RideService rideService, RatingService ratingService,
            RideRequestRepository rideRequestRepository,
            PaymentService paymentService
    ) {
        this.driverRepository = driverRepository;
        this.userRepository = userRepository;
        this.modelMapper = modelMapper;
        this.rideService = rideService;
        this.ratingService = ratingService;
        this.rideRequestRepository = rideRequestRepository;
        this.paymentService = paymentService;
    }

    private Driver getCurrentDriver() {

        return driverRepository.findByUser(getCurrentUser())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Driver profile not found"
                        )
                );
    }

    private User getCurrentUser() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        String email = authentication.getName();

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User not found"
                        )
                );
    }

    @Override
    @Transactional
    public RideDto acceptRide(Long rideRequestId) {

        // Lock the driver so simultaneous accepts run one at a time and cannot
        // both pass the active ride check.
        Driver driver = driverRepository.findByUserForUpdate(getCurrentUser())
                .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found"));
        // Lock the request so it cannot move to another driver or expire while
        // this driver is accepting it.
        RideRequest rideRequest = rideRequestRepository.findByIdForUpdate(rideRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride request not found"));

        if (rideRequest.getUnresponsiveDriverIds().contains(driver.getId())) {
            throw new IllegalStateException(
                    "The time to accept this ride request has run out"
            );
        }

        if (rideRequest.getDriver() == null
                || !rideRequest.getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Ride request is not assigned to this driver");
        }

        if (rideRequest.getRideRequestStatus() != RideRequestStatus.ASSIGNED) {
            throw new IllegalStateException("Ride request cannot be accepted");
        }

        return toRideDto(rideService.createNewRide(rideRequest, driver));
    }

    @Override
    public RideDto cancelRide(Long rideId) {
        return null;
    }

    @Override
    @Transactional
    public RideDto startRide(Long rideId, String otp) {

        Driver driver = getCurrentDriver();

        Ride ride = rideService.getRideById(rideId);

        if (ride.getDriver() == null
                || !ride.getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException(
                    "Ride is not assigned to this driver"
            );
        }

        if (ride.getOtp() == null || !ride.getOtp().equals(otp)) {
            throw new IllegalArgumentException("Incorrect OTP");
        }

        Ride updatedRide =
                rideService.updateRideStatus(
                        ride,
                        RideStatus.ONGOING
                );

        return toRideDto(updatedRide);
    }

    @Override
    @Transactional
    public RideDto endRide(Long rideId) {

        // Lock the driver so simultaneous requests to end the same ride run one
        // at a time and the rider is charged once.
        Driver driver = driverRepository.findByUserForUpdate(getCurrentUser())
                .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found"));

        Ride ride = rideService.getRideById(rideId);

        if (ride.getDriver() == null
                || !ride.getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException(
                    "Ride is not assigned to this driver"
            );
        }

        Ride updatedRide =
                rideService.updateRideStatus(
                        ride,
                        RideStatus.ENDED
                );

        paymentService.payForRide(updatedRide);

        driver.setAvailable(true);
        driverRepository.save(driver);

        return toRideDto(updatedRide);
    }

    @Override
    public RiderDto rateRider(
            Long rideId,
            Integer rating
    ) {

        Driver driver = getCurrentDriver();

        Rider rider =
                ratingService.rateRider(
                        rideId,
                        driver.getUser(),
                        rating
                );

        return modelMapper.map(
                rider,
                RiderDto.class
        );
    }

    @Override
    @Transactional(readOnly = true)
    public DriverDto getMyProfile() {

        Driver driver = getCurrentDriver();

        return modelMapper.map(
                driver,
                DriverDto.class
        );
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDto<RideDto> getAllMyRides(
            int page,
            int size
    ) {

        Driver driver = getCurrentDriver();

        return PageResponseDto.from(
                rideService.getAllRidesOfDriver(
                        driver,
                        PaginationUtils.createPageRequest(page, size)
                ).map(this::toRideDto)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<RideRequestDto> getAssignedRideRequests() {

        Driver driver = getCurrentDriver();
        return rideRequestRepository.findByDriverAndRideRequestStatus(
                        driver,
                        RideRequestStatus.ASSIGNED
                ).stream()
                .map(this::toRideRequestDto)
                .toList();
    }

    private RideDto toRideDto(Ride ride) {

        RideDto rideDto =
                modelMapper.map(
                        ride,
                        RideDto.class
                );

        rideDto.setPickupLocation(
                GeometryUtils.toLocationDto(
                        ride.getPickupLocation()
                )
        );

        rideDto.setDropLocation(
                GeometryUtils.toLocationDto(
                        ride.getDropOffLocation()
                )
        );

        return rideDto;
    }

    private RideRequestDto toRideRequestDto(RideRequest rideRequest) {
        RideRequestDto dto = modelMapper.map(rideRequest, RideRequestDto.class);
        dto.setPickupLocation(GeometryUtils.toLocationDto(rideRequest.getPickupLocation()));
        dto.setDropLocation(GeometryUtils.toLocationDto(rideRequest.getDropOffLocation()));
        dto.setRideId(null);
        return dto;
    }
}
