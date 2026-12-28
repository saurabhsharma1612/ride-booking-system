package com.saurabh.ridebooking.repository;

import com.saurabh.ridebooking.entities.Payment;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.entities.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByRide(Ride ride);

    List<Payment> findByRide_Rider_UserAndPaymentStatusOrderById(
            User user,
            PaymentStatus paymentStatus
    );

    @Query("""
        SELECT DISTINCT p.ride.driver.user
        FROM Payment p
        WHERE p.ride.rider.user = :rider
          AND p.paymentStatus = com.saurabh.ridebooking.entities.enums.PaymentStatus.PENDING
        """)
    List<User> findDriversAwaitingPaymentFrom(User rider);
}
