package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.RideRequest;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.stereotype.Repository;

import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Rider;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface RideRequestRepository extends JpaRepository<RideRequest, Long> {

    List<RideRequest> findByDriverAndRideRequestStatus(
            Driver driver,
            RideRequestStatus rideRequestStatus
    );

    List<RideRequest> findByRiderAndRideRequestStatusInOrderById(
            Rider rider,
            Collection<RideRequestStatus> rideRequestStatuses
    );

    // Only the ids, so that each request can then be read fresh under a lock.
    @Query("""
        SELECT r.id
        FROM RideRequest r
        WHERE r.driver = :driver
          AND r.rideRequestStatus = RideRequestStatus.ASSIGNED
        """)
    List<Long> findOfferedIds(Driver driver);

    boolean existsByDriverAndRideRequestStatus(
            Driver driver,
            RideRequestStatus rideRequestStatus
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RideRequest r WHERE r.id = :id")
    Optional<RideRequest> findByIdForUpdate(Long id);

    // A lock timeout of -2 means SKIP LOCKED.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("SELECT r FROM RideRequest r WHERE r.id = :id")
    Optional<RideRequest> findByIdForUpdateSkipLocked(Long id);

    // Requests without a driver, and requests whose driver was offered them
    // before the given time and has not accepted. Oldest first.
    @Query("""
        SELECT r.id
        FROM RideRequest r
        WHERE r.rideRequestStatus = RideRequestStatus.PENDING
           OR (r.rideRequestStatus = RideRequestStatus.ASSIGNED
               AND (r.offeredAt IS NULL OR r.offeredAt <= :offeredBefore))
        ORDER BY r.requestedTime, r.id
        """)
    List<Long> findUnansweredIds(LocalDateTime offeredBefore);
}
