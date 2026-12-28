package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.LocationDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.dto.RiderDto;
import com.saurabh.ridebooking.dto.RideRequestDto;

import java.util.List;

public interface DriverService {

    RideDto acceptRide(Long rideId);

    void declineRide(Long rideRequestId);

    RideDto cancelRide(Long rideId);

    RideDto startRide(Long rideId, String otp);

    RideDto endRide(Long rideId);

    RiderDto rateRider(Long rideId, Integer rating);

    DriverDto getMyProfile();

    DriverDto goOnline();

    DriverDto goOffline();

    void updateLocation(LocationDto location);

    PageResponseDto<RideDto> getAllMyRides(int page, int size);

    List<RideRequestDto> getAssignedRideRequests();
}
