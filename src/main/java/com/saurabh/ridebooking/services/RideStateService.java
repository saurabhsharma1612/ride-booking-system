package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.DriverLocationDto;
import com.saurabh.ridebooking.dto.DriverStateDto;
import com.saurabh.ridebooking.dto.RiderStateDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.DriverRepository;
import com.saurabh.ridebooking.repository.RideRepository;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.utils.GeometryUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Reads what is in progress for a user, for the first live update they get. */
@Service
public class RideStateService {

    private final RiderRepository riderRepository;
    private final DriverRepository driverRepository;
    private final RideRequestRepository rideRequestRepository;
    private final RideRepository rideRepository;
    private final RideMapper rideMapper;

    public RideStateService(
            RiderRepository riderRepository,
            DriverRepository driverRepository,
            RideRequestRepository rideRequestRepository,
            RideRepository rideRepository,
            RideMapper rideMapper
    ) {
        this.riderRepository = riderRepository;
        this.driverRepository = driverRepository;
        this.rideRequestRepository = rideRequestRepository;
        this.rideRepository = rideRepository;
        this.rideMapper = rideMapper;
    }

    @Transactional(readOnly = true)
    public RiderStateDto getRiderState(long userId) {

        Rider rider = riderRepository.findByUser_Id(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Rider profile not found")
                );

        List<Ride> rides = rideRepository.findByRiderAndRideStatusInOrderById(
                rider,
                RideStatus.ACTIVE
        );

        return new RiderStateDto(
                rideRequestRepository
                        .findByRiderAndRideRequestStatusInOrderById(
                                rider,
                                List.of(
                                        RideRequestStatus.PENDING,
                                        RideRequestStatus.ASSIGNED
                                )
                        ).stream()
                        .map(rideMapper::toRideRequestDto)
                        .toList(),
                rides.stream().map(rideMapper::toRiderRideDto).toList(),
                rides.stream()
                        .filter(ride -> ride.getDriver() != null
                                && ride.getDriver().getCurrentLocation() != null)
                        .map(ride -> new DriverLocationDto(
                                ride.getId(),
                                GeometryUtils.toLocationDto(
                                        ride.getDriver().getCurrentLocation()
                                )
                        ))
                        .toList()
        );
    }

    @Transactional(readOnly = true)
    public DriverStateDto getDriverState(long userId) {

        Driver driver = driverRepository.findByUser_Id(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Driver profile not found")
                );

        return new DriverStateDto(
                rideRequestRepository.findByDriverAndRideRequestStatus(
                                driver,
                                RideRequestStatus.ASSIGNED
                        ).stream()
                        .map(rideMapper::toRideRequestDto)
                        .toList(),
                rideRepository.findByDriverAndRideStatusInOrderById(
                                driver,
                                RideStatus.ACTIVE
                        ).stream()
                        .map(rideMapper::toDriverRideDto)
                        .toList()
        );
    }
}
