package com.saurabh.ridebooking.entities;


import com.saurabh.ridebooking.entities.enums.PaymentMethod;
import com.saurabh.ridebooking.entities.enums.RideRequestStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.locationtech.jts.geom.Point;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Getter
@Setter
public class RideRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(columnDefinition = "Geometry(Point, 4326)")
    private Point pickupLocation;

    @Column(columnDefinition = "Geometry(Point, 4326)")
    private Point dropOffLocation;

    private Double fare;

    @CreationTimestamp
    private LocalDateTime requestedTime;

    @ManyToOne(fetch = FetchType.LAZY)
    private Rider rider;

    @ManyToOne(fetch = FetchType.LAZY)
    private Driver driver;

    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    private RideRequestStatus rideRequestStatus;

    // When the current driver was offered this request.
    private LocalDateTime offeredAt;

    // When the search for a driver last started over because the driver who had
    // accepted cancelled. Null if that never happened.
    private LocalDateTime searchRestartedAt;

    // Drivers who are not offered this request again: they let the offer time
    // out, declined it, went offline, or accepted it and then cancelled.
    @ElementCollection
    @CollectionTable(
            name = "ride_request_unresponsive_driver",
            joinColumns = @JoinColumn(name = "ride_request_id")
    )
    @Column(name = "driver_id")
    private Set<Long> unresponsiveDriverIds = new HashSet<>();

}
