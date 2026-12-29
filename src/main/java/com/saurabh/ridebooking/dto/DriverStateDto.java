package com.saurabh.ridebooking.dto;

import java.util.List;

/** Everything in progress for a driver when they connect for live updates. */
public record DriverStateDto(
        List<RideRequestDto> rideRequests,
        List<RideDto> rides
) {
}
