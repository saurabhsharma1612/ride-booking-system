package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.Ride;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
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

    /** Rides with the status and with the user on either side. Null means any. */
    @EntityGraph(attributePaths = {"rider.user", "driver.user"})
    @Query("""
        SELECT r
        FROM Ride r
        LEFT JOIN r.rider rider
        LEFT JOIN r.driver driver
        WHERE (:status IS NULL OR r.rideStatus = :status)
          AND (:userId IS NULL OR rider.user.id = :userId OR driver.user.id = :userId)
        """)
    Page<Ride> search(RideStatus status, Long userId, Pageable pageable);

}
