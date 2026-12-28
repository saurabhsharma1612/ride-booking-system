package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.LocationDto;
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
import com.saurabh.ridebooking.exceptions.IncorrectOtpException;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.services.DriverService;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.utils.GeometryUtils;
import org.locationtech.jts.geom.GeometryFactory;
import org.modelmapper.ModelMapper;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.saurabh.ridebooking.utils.PaginationUtils;

import java.util.List;

@Service
public class DriverServiceImpl implements DriverService {

    private static final int MAX_OTP_ATTEMPTS = 5;

    private final DriverRepository driverRepository;
    private final UserRepository userRepository;
    private final ModelMapper modelMapper;
    private final RideService rideService;
    private final RatingService ratingService;
    private final RideRequestRepository rideRequestRepository;
    private final PaymentService paymentService;
    private final GeometryFactory geometryFactory;

    public DriverServiceImpl(
            DriverRepository driverRepository,
            UserRepository userRepository,
            ModelMapper modelMapper,
            RideService rideService, RatingService ratingService,
            RideRequestRepository rideRequestRepository,
            PaymentService paymentService,
            GeometryFactory geometryFactory
    ) {
        this.driverRepository = driverRepository;
        this.userRepository = userRepository;
        this.modelMapper = modelMapper;
        this.rideService = rideService;
        this.ratingService = ratingService;
        this.rideRequestRepository = rideRequestRepository;
        this.paymentService = paymentService;
        this.geometryFactory = geometryFactory;
    }

    private Driver getCurrentDriver() {

        return driverRepository.findByUser(getCurrentUser())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Driver profile not found"
                        )
                );
    }

    private Driver getCurrentDriverForUpdate() {

        return driverRepository.findByUserForUpdate(getCurrentUser())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Driver profile not found"
                        )
                );
    }

    private RideRequest getOfferForUpdate(Long rideRequestId, Driver driver) {

        // Lock the request so it cannot be cancelled, move to another driver or
        // expire while this driver is answering it.
        RideRequest rideRequest = rideRequestRepository.findByIdForUpdate(rideRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("Ride request not found"));

        if (rideRequest.getUnresponsiveDriverIds().contains(driver.getId())) {
            throw new IllegalStateException(
                    "This ride request is no longer offered to you"
            );
        }

        if (rideRequest.getDriver() == null
                || !rideRequest.getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException("Ride request is not assigned to this driver");
        }

        if (rideRequest.getRideRequestStatus() != RideRequestStatus.ASSIGNED) {
            throw new IllegalStateException(
                    "Ride request is no longer waiting for an answer"
            );
        }

        return rideRequest;
    }

    private boolean isOfferedTo(RideRequest rideRequest, Driver driver) {

        return rideRequest.getRideRequestStatus() == RideRequestStatus.ASSIGNED
                && rideRequest.getDriver() != null
                && rideRequest.getDriver().getId().equals(driver.getId());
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
        Driver driver = getCurrentDriverForUpdate();
        RideRequest rideRequest = getOfferForUpdate(rideRequestId, driver);

        return toRideDto(rideService.createNewRide(rideRequest, driver));
    }

    @Override
    @Transactional
    public void declineRide(Long rideRequestId) {

        Driver driver = getCurrentDriverForUpdate();

        rideService.moveToNextDriver(getOfferForUpdate(rideRequestId, driver));
    }

    @Override
    @Transactional
    public RideDto cancelRide(Long rideId) {

        // Lock the driver so the rider cannot cancel the same ride meanwhile.
        Driver driver = getCurrentDriverForUpdate();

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
                        RideStatus.CANCELLED
                );

        driver.setAvailable(true);
        driverRepository.save(driver);

        rideService.findReplacementDriver(updatedRide);

        return toRideDto(updatedRide);
    }

    @Override
    @Transactional
    public DriverDto goOnline() {

        return setAvailable(true);
    }

    @Override
    @Transactional
    public DriverDto goOffline() {

        return setAvailable(false);
    }

    private DriverDto setAvailable(boolean available) {

        // No request can be offered to the driver while this lock is held.
        Driver driver = getCurrentDriverForUpdate();

        // A driver is unavailable during a ride and available again after it,
        // so a change made now would be lost or lead to a second ride.
        if (rideService.hasActiveRide(driver)) {
            throw new IllegalStateException(
                    "Finish or cancel your current ride first"
            );
        }

        driver.setAvailable(available);
        driverRepository.save(driver);

        if (!available) {
            for (Long id : rideRequestRepository.findOfferedIds(driver)) {
                rideRequestRepository.findByIdForUpdate(id)
                        // It may have timed out before it was locked.
                        .filter(request -> isOfferedTo(request, driver))
                        .ifPresent(rideService::moveToNextDriver);
            }
        }

        return modelMapper.map(driver, DriverDto.class);
    }

    @Override
    @Transactional
    public void updateLocation(LocationDto location) {

        // Saving a driver writes every column, so without the lock this could
        // undo a change to their availability.
        Driver driver = getCurrentDriverForUpdate();

        driver.setCurrentLocation(
                GeometryUtils.toPoint(location, geometryFactory)
        );
        driverRepository.save(driver);
    }

    // A wrong OTP must still commit, or the failed attempt would not be counted.
    @Override
    @Transactional(noRollbackFor = IncorrectOtpException.class)
    public RideDto startRide(Long rideId, String otp) {

        // Lock the driver so the rider cannot cancel the ride as it starts, and
        // so simultaneous wrong guesses are all counted.
        Driver driver = getCurrentDriverForUpdate();

        Ride ride = rideService.getRideById(rideId);

        if (ride.getDriver() == null
                || !ride.getDriver().getId().equals(driver.getId())) {
            throw new ForbiddenException(
                    "Ride is not assigned to this driver"
            );
        }

        if (ride.getRideStatus() != RideStatus.CONFIRMED) {
            throw new IllegalStateException("Ride is not waiting to start");
        }

        if (ride.getWrongOtpAttempts() >= MAX_OTP_ATTEMPTS) {
            throw new IllegalStateException(
                    "Too many incorrect OTPs. This ride can only be cancelled"
            );
        }

        if (ride.getOtp() == null || !ride.getOtp().equals(otp)) {
            throw countWrongOtp(ride);
        }

        Ride updatedRide =
                rideService.updateRideStatus(
                        ride,
                        RideStatus.ONGOING
                );

        return toRideDto(updatedRide);
    }

    private IncorrectOtpException countWrongOtp(Ride ride) {

        // Saved when the transaction commits.
        ride.setWrongOtpAttempts(ride.getWrongOtpAttempts() + 1);

        int attemptsLeft = MAX_OTP_ATTEMPTS - ride.getWrongOtpAttempts();

        return new IncorrectOtpException(
                attemptsLeft > 0
                        ? "Incorrect OTP. Attempts left: " + attemptsLeft
                        : "Incorrect OTP. No attempts left, so this ride can only be cancelled"
        );
    }

    @Override
    @Transactional
    public RideDto endRide(Long rideId) {

        // Lock the driver so simultaneous requests to end the same ride run one
        // at a time and the rider is charged once.
        Driver driver = getCurrentDriverForUpdate();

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
