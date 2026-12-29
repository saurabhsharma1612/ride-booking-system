package com.saurabh.ridebooking.dto;

/** Where the driver of an active ride is, sent to that ride's rider. */
public record DriverLocationDto(
        Long rideId,
        LocationDto location
) {
}
