package com.saurabh.ridebooking.dto;

import java.util.List;

/** Everything in progress for a rider when they connect for live updates. */
public record RiderStateDto(
        List<RideRequestDto> rideRequests,
        List<RiderRideDto> rides,
        List<DriverLocationDto> driverLocations
) {
}
