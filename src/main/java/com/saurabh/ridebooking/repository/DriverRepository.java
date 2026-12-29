package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.User;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.locationtech.jts.geom.Point;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DriverRepository extends JpaRepository<Driver, Long> {

    @Query(value = """
        SELECT d.*
        FROM driver d
        WHERE d.available = true
          AND ST_DWithin(
              d.current_location::geography,
              ST_SetSRID(:pickUpLocation, 4326)::geography,
              10000
          )
          AND NOT EXISTS (
              SELECT 1
              FROM ride_request r
              WHERE r.driver_id = d.id
                AND r.ride_request_status = 'ASSIGNED'
          )
          AND NOT EXISTS (
              SELECT 1
              FROM ride_request_unresponsive_driver u
              WHERE u.driver_id = d.id
                AND u.ride_request_id = :rideRequestId
          )
        ORDER BY ST_Distance(
            d.current_location::geography,
            ST_SetSRID(:pickUpLocation, 4326)::geography
        )
        LIMIT 10
        """, nativeQuery = true)
    List<Driver> findTenNearestDrivers(Point pickUpLocation, Long rideRequestId);

    @Query(value = """
        SELECT d.*
        FROM driver d
        WHERE d.available = true
          AND ST_DWithin(
              d.current_location::geography,
              ST_SetSRID(:pickUpLocation, 4326)::geography,
              15000
          )
          AND NOT EXISTS (
              SELECT 1
              FROM ride_request r
              WHERE r.driver_id = d.id
                AND r.ride_request_status = 'ASSIGNED'
          )
          AND NOT EXISTS (
              SELECT 1
              FROM ride_request_unresponsive_driver u
              WHERE u.driver_id = d.id
                AND u.ride_request_id = :rideRequestId
          )
        ORDER BY d.rating DESC
        LIMIT 10
        """, nativeQuery = true)
    List<Driver> findTenNearbyTopRatedDrivers(Point pickUpLocation, Long rideRequestId);

    Optional<Driver> findByUser(User user);

    Optional<Driver> findByUser_Id(long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Driver d WHERE d.user = :user")
    Optional<Driver> findByUserForUpdate(User user);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT d
        FROM Driver d
        WHERE d.id = (SELECT r.driver.id FROM Ride r WHERE r.id = :rideId)
        """)
    Optional<Driver> findByRideIdForUpdate(Long rideId);

    // A lock timeout of -2 means SKIP LOCKED: a driver another transaction is
    // working with is left out instead of waited for.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("SELECT d FROM Driver d WHERE d.id = :id AND d.available = true")
    Optional<Driver> lockIfAvailable(Long id);
}