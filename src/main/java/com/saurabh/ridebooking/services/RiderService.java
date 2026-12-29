package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.FareEstimateDto;
import com.saurabh.ridebooking.dto.FareEstimateRequestDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RiderRideDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.dto.RiderDto;
import com.saurabh.ridebooking.entities.RideRequest;

public interface RiderService {

    /** Works out what a ride would cost, without requesting or saving anything. */
    FareEstimateDto estimateFare(FareEstimateRequestDto fareEstimateRequestDto);

    RideRequestDto requestRide(RideRequestDto rideRequestDto);

    RideRequestDto getMyRideRequest(Long rideRequestId);

    RideRequestDto cancelRideRequest(Long rideRequestId);

    RiderRideDto cancelRide(Long rideId);

    DriverDto rateDriver(Long rideId, Integer rating);

    RiderDto getMyProfile();

    PageResponseDto<RiderRideDto> getAllMyRides(int page, int size);
}
