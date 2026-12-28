package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.configs.RideRequestProperties;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RideRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategySelector;
import com.saurabh.ridebooking.utils.GeometryUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

@Service
public class RideServiceImpl implements RideService {

    private static final Set<RideStatus> ACTIVE_RIDE_STATUSES =
            EnumSet.of(RideStatus.CONFIRMED, RideStatus.ONGOING);

    private final RideRepository rideRepository;
    private final RideRequestRepository rideRequestRepository;
    private final DriverRepository driverRepository;
    private final DriverMatchingStrategySelector driverMatchingStrategySelector;
    private final RideRequestProperties rideRequestProperties;

    private final SecureRandom secureRandom = new SecureRandom();

    public RideServiceImpl(
            RideRepository rideRepository,
            RideRequestRepository rideRequestRepository,
            DriverRepository driverRepository,
            DriverMatchingStrategySelector driverMatchingStrategySelector,
            RideRequestProperties rideRequestProperties
    ) {
        this.rideRepository = rideRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.driverRepository = driverRepository;
        this.driverMatchingStrategySelector = driverMatchingStrategySelector;
        this.rideRequestProperties = rideRequestProperties;
    }

    @Override
    @Transactional
    public RideRequest matchWithDrivers(RideRequestDto rideRequestDto) {

        if (rideRequestDto.getId() == null) {
            throw new IllegalArgumentException(
                    "Ride request id is required"
            );
        }

        RideRequest rideRequest =
                rideRequestRepository.findById(
                        rideRequestDto.getId()
                ).orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Ride request not found"
                        )
                );

        if (rideRequest.getRideRequestStatus() != RideRequestStatus.PENDING) {
            return null;
        }

        return offerToNextDriver(rideRequest) ? rideRequest : null;
    }

    @Override
    @Transactional
    public void handleUnansweredRequest(Long rideRequestId) {

        // Skipped when locked: the driver may be accepting it right now.
        RideRequest rideRequest = rideRequestRepository
                .findByIdForUpdateSkipLocked(rideRequestId)
                .orElse(null);

        if (rideRequest == null) {
            return;
        }

        if (rideRequest.getRideRequestStatus() == RideRequestStatus.ASSIGNED) {

            if (rideRequest.getOfferedAt() != null
                    && rideRequest.getOfferedAt()
                    .plus(rideRequestProperties.driverResponseTimeout())
                    .isAfter(LocalDateTime.now())) {
                return;
            }

            withdrawFromDriver(rideRequest);

        } else if (rideRequest.getRideRequestStatus() != RideRequestStatus.PENDING) {
            return;
        }

        offerOrExpire(rideRequest);
    }

    @Override
    @Transactional
    public void moveToNextDriver(RideRequest rideRequest) {

        if (rideRequest.getRideRequestStatus() != RideRequestStatus.ASSIGNED) {
            throw new IllegalStateException(
                    "Ride request is not waiting for a driver's answer"
            );
        }

        withdrawFromDriver(rideRequest);
        offerOrExpire(rideRequest);
    }

    @Override
    @Transactional
    public void findReplacementDriver(Ride cancelledRide) {

        if (cancelledRide.getRideRequest() == null) {
            return;
        }

        RideRequest rideRequest = rideRequestRepository
                .findByIdForUpdate(cancelledRide.getRideRequest().getId())
                .orElse(null);

        if (rideRequest == null
                || rideRequest.getRideRequestStatus() != RideRequestStatus.CONFIRMED) {
            return;
        }

        withdrawFromDriver(rideRequest);
        rideRequest.setSearchRestartedAt(LocalDateTime.now());
        offerOrExpire(rideRequest);
    }

    private void withdrawFromDriver(RideRequest rideRequest) {

        if (rideRequest.getDriver() != null) {
            rideRequest.getUnresponsiveDriverIds()
                    .add(rideRequest.getDriver().getId());
        }
        rideRequest.setDriver(null);
        rideRequest.setOfferedAt(null);
        rideRequest.setRideRequestStatus(RideRequestStatus.PENDING);
    }

    private void offerOrExpire(RideRequest rideRequest) {

        LocalDateTime searchStartedAt = rideRequest.getSearchRestartedAt() != null
                ? rideRequest.getSearchRestartedAt()
                : rideRequest.getRequestedTime();

        if (!searchStartedAt
                .plus(rideRequestProperties.maxWait())
                .isAfter(LocalDateTime.now())) {
            rideRequest.setRideRequestStatus(RideRequestStatus.EXPIRED);
            rideRequestRepository.save(rideRequest);
            return;
        }

        if (!offerToNextDriver(rideRequest)) {
            rideRequestRepository.save(rideRequest);
        }
    }

    private boolean offerToNextDriver(RideRequest rideRequest) {

        RideRequestDto criteria = new RideRequestDto();
        criteria.setId(rideRequest.getId());
        criteria.setPickupLocation(
                GeometryUtils.toLocationDto(rideRequest.getPickupLocation())
        );

        for (Driver candidate : driverMatchingStrategySelector
                .getStrategy()
                .findMatchingDriver(criteria)) {

            if (isSameUser(candidate, rideRequest.getRider())) {
                continue;
            }

            // Offers are made while holding the driver's lock, and the check for
            // an open offer runs after taking it, so a driver never holds two.
            Driver driver = driverRepository.lockIfAvailable(candidate.getId())
                    .orElse(null);

            if (driver == null
                    || rideRequestRepository.existsByDriverAndRideRequestStatus(
                    driver,
                    RideRequestStatus.ASSIGNED
            )) {
                continue;
            }

            rideRequest.setDriver(driver);
            rideRequest.setOfferedAt(LocalDateTime.now());
            rideRequest.setRideRequestStatus(RideRequestStatus.ASSIGNED);
            rideRequestRepository.save(rideRequest);
            return true;
        }

        return false;
    }

    @Override
    @Transactional
    public Ride createNewRide(
            RideRequest rideRequest,
            Driver driver
    ) {

        if (hasActiveRide(driver)) {
            throw new IllegalStateException(
                    "Driver already has an active ride"
            );
        }

        Ride ride = new Ride();

        ride.setPickupLocation(
                rideRequest.getPickupLocation()
        );

        ride.setDropOffLocation(
                rideRequest.getDropOffLocation()
        );

        ride.setRider(
                rideRequest.getRider()
        );

        ride.setDriver(driver);

        ride.setRideRequest(rideRequest);

        ride.setPaymentMethod(
                rideRequest.getPaymentMethod()
        );

        ride.setFare(
                rideRequest.getFare()
        );

        ride.setOtp(
                generateOtp()
        );

        ride.setRideStatus(
                RideStatus.CONFIRMED
        );

        Ride savedRide = rideRepository.save(ride);

        rideRequest.setRideRequestStatus(
                RideRequestStatus.CONFIRMED
        );

        rideRequestRepository.save(rideRequest);

        driver.setAvailable(false);
        driverRepository.save(driver);

        return savedRide;
    }

    @Override
    @Transactional
    public Ride updateRideStatus(
            Ride ride,
            RideStatus rideStatus
    ) {

        validateStatusTransition(
                ride.getRideStatus(),
                rideStatus
        );

        ride.setRideStatus(rideStatus);

        if (rideStatus == RideStatus.ONGOING) {
            ride.setStartedAt(
                    java.time.LocalDateTime.now()
            );
        }

        if (rideStatus == RideStatus.ENDED) {
            ride.setEndedAt(
                    java.time.LocalDateTime.now()
            );
        }

        return rideRepository.save(ride);
    }

    @Override
    public Ride getRideById(Long rideId) {

        return rideRepository.findById(rideId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Ride not found"
                        )
                );
    }

    @Override
    @Transactional
    public Ride getRideByIdForUpdate(Long rideId) {

        driverRepository.findByRideIdForUpdate(rideId);

        return getRideById(rideId);
    }

    @Override
    public boolean hasActiveRide(Driver driver) {

        return rideRepository.existsByDriverAndRideStatusIn(
                driver,
                ACTIVE_RIDE_STATUSES
        );
    }

    @Override
    public Page<Ride> getAllRidesOfRider(
            Rider rider,
            PageRequest pageRequest
    ) {

        return rideRepository.findByRider(
                rider,
                pageRequest
        );
    }

    @Override
    public Page<Ride> getAllRidesOfDriver(
            Driver driver,
            PageRequest pageRequest
    ) {

        return rideRepository.findByDriver(
                driver,
                pageRequest
        );
    }

    private boolean isSameUser(Driver driver, Rider rider) {

        return driver.getUser() != null
                && rider != null
                && rider.getUser() != null
                && driver.getUser().getId() == rider.getUser().getId();
    }

    private String generateOtp() {

        int otp = 100000 + secureRandom.nextInt(900000);

        return String.valueOf(otp);
    }

    private void validateStatusTransition(
            RideStatus currentStatus,
            RideStatus newStatus
    ) {

        boolean valid = switch (currentStatus) {

            case CONFIRMED ->
                    newStatus == RideStatus.ONGOING
                            || newStatus == RideStatus.CANCELLED;

            case ONGOING ->
                    newStatus == RideStatus.ENDED;

            case ENDED, CANCELLED ->
                    false;
        };

        if (!valid) {
            throw new IllegalStateException(
                    "Invalid ride status transition: "
                            + currentStatus
                            + " -> "
                            + newStatus
            );
        }
    }
}
