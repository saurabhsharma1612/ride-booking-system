package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.List;

public interface RideService {

    Ride getRideById(Long rideId);

    /**
     * Locks the ride's driver before reading the ride, so that the rider and
     * the driver cannot change the same ride at once.
     */
    Ride getRideByIdForUpdate(Long rideId);

    boolean hasActiveRide(Driver driver);

    List<Ride> getActiveRides(Driver driver);

    RideRequest matchWithDrivers(RideRequestDto rideRequestDto);

    /**
     * Offers a waiting request to the next driver, or expires it once it has
     * waited too long. Does nothing if the request no longer needs a driver or
     * its current driver still has time to accept.
     */
    void handleUnansweredRequest(Long rideRequestId);

    /**
     * Takes an offered request away from its current driver, who is not offered
     * it again, and offers it to the next one. The caller must hold the
     * request's lock.
     */
    void moveToNextDriver(RideRequest rideRequest);

    /**
     * Looks for another driver after the driver of an accepted ride cancelled.
     * The rider's request gets the full waiting time again.
     */
    void findReplacementDriver(Ride cancelledRide);

    Ride createNewRide(RideRequest rideRequest, Driver driver);

    Ride updateRideStatus(Ride ride, RideStatus rideStatus);

    Page<Ride> getAllRidesOfRider(Rider rider, PageRequest pageRequest);

    Page<Ride> getAllRidesOfDriver(Driver driver, PageRequest pageRequest);

}
