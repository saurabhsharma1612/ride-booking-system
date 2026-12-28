package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.configs.RideRequestProperties;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class UnansweredRideRequestScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(UnansweredRideRequestScheduler.class);

    private final RideRequestRepository rideRequestRepository;
    private final RideService rideService;
    private final RideRequestProperties properties;

    public UnansweredRideRequestScheduler(
            RideRequestRepository rideRequestRepository,
            RideService rideService,
            RideRequestProperties properties
    ) {
        this.rideRequestRepository = rideRequestRepository;
        this.rideService = rideService;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${ride.request.check-interval:5s}")
    public void handleUnansweredRequests() {

        LocalDateTime offeredBefore = LocalDateTime.now()
                .minus(properties.driverResponseTimeout());

        for (Long id : rideRequestRepository.findUnansweredIds(offeredBefore)) {
            // Each request has its own transaction, so one failure does not
            // hold up the others.
            try {
                rideService.handleUnansweredRequest(id);
            } catch (RuntimeException ex) {
                log.error("Could not handle unanswered ride request {}", id, ex);
            }
        }
    }
}
