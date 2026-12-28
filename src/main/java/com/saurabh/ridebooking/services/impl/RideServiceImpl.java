package com.saurabh.ridebooking.services.impl;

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
import com.saurabh.ridebooking.strategies.DriverMatchingStrategy;
import com.saurabh.ridebooking.strategies.DriverMatchingStrategySelector;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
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

    private final SecureRandom secureRandom = new SecureRandom();

    public RideServiceImpl(
            RideRepository rideRepository,
            RideRequestRepository rideRequestRepository,
            DriverRepository driverRepository,
            DriverMatchingStrategySelector driverMatchingStrategySelector
    ) {
        this.rideRepository = rideRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.driverRepository = driverRepository;
        this.driverMatchingStrategySelector = driverMatchingStrategySelector;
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

        var drivers =
                driverMatchingStrategySelector
                        .getStrategy()
                        .findMatchingDriver(rideRequestDto)
                        .stream()
                        .filter(driver -> !isSameUser(
                                driver,
                                rideRequest.getRider()
                        ))
                        .toList();

        if (drivers.isEmpty()) {
            return null;
        }

        rideRequest.setDriver(drivers.get(0));
        rideRequest.setRideRequestStatus(RideRequestStatus.ASSIGNED);

        return rideRequestRepository.save(rideRequest);
    }

    @Override
    @Transactional
    public Ride createNewRide(
            RideRequest rideRequest,
            Driver driver
    ) {

        if (rideRepository.existsByDriverAndRideStatusIn(
                driver,
                ACTIVE_RIDE_STATUSES
        )) {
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
