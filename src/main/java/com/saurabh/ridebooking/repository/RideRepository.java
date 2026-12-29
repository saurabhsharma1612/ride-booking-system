package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.Ride;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;

@Repository
public interface RideRepository extends JpaRepository<Ride, Long> {

    Page<Ride> findByRider(Rider rider, Pageable pageable);

    Page<Ride> findByDriver(Driver driver, Pageable pageable);

    List<Ride> findByRiderAndRideStatusInOrderById(
            Rider rider,
            Collection<RideStatus> rideStatuses
    );

    List<Ride> findByDriverAndRideStatusInOrderById(
            Driver driver,
            Collection<RideStatus> rideStatuses
    );

    boolean existsByDriverAndRideStatusIn(
            Driver driver,
            Collection<RideStatus> rideStatuses
    );

}
