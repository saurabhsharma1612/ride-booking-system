package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.RideRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;

import java.util.List;

@Repository
public interface RideRequestRepository extends JpaRepository<RideRequest, Long> {

    List<RideRequest> findByDriverAndRideRequestStatus(
            Driver driver,
            RideRequestStatus rideRequestStatus
    );
}
