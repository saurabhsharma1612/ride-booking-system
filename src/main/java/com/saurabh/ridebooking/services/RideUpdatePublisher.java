package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.DriverLocationDto;
import com.saurabh.ridebooking.dto.OfferWithdrawnDto;
import com.saurabh.ridebooking.entities.Driver;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.services.LiveUpdate.Audience;
import com.saurabh.ridebooking.services.LiveUpdate.Channel;
import com.saurabh.ridebooking.utils.GeometryUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Announces changes to the rider and driver they concern. Call it inside the
 * transaction that makes the change: the update is only sent once that commits.
 */
@Component
public class RideUpdatePublisher {

    private final ApplicationEventPublisher eventPublisher;
    private final RideMapper rideMapper;

    public RideUpdatePublisher(
            ApplicationEventPublisher eventPublisher,
            RideMapper rideMapper
    ) {
        this.eventPublisher = eventPublisher;
        this.rideMapper = rideMapper;
    }

    /** Tells the rider that the status of their request changed. */
    public void requestChanged(RideRequest rideRequest) {

        publish(
                new Channel(
                        Audience.RIDER,
                        rideRequest.getRider().getUser().getId()
                ),
                "ride-request",
                rideMapper.toRideRequestDto(rideRequest)
        );
    }

    /** Tells the request's current driver that it is offered to them. */
    public void offered(RideRequest rideRequest) {

        publish(
                driverChannel(rideRequest.getDriver()),
                "ride-request",
                rideMapper.toRideRequestDto(rideRequest)
        );
    }

    public void offerWithdrawn(RideRequest rideRequest, Driver driver) {

        publish(
                driverChannel(driver),
                "offer-withdrawn",
                new OfferWithdrawnDto(rideRequest.getId())
        );
    }

    /** Tells both sides. Only the rider's copy can contain the OTP. */
    public void rideChanged(Ride ride) {

        publish(riderChannel(ride), "ride", rideMapper.toRiderRideDto(ride));

        if (ride.getDriver() != null) {
            publish(
                    driverChannel(ride.getDriver()),
                    "ride",
                    rideMapper.toDriverRideDto(ride)
            );
        }
    }

    /** Tells the rider of an active ride where its driver is. */
    public void driverMoved(Ride ride) {

        if (ride.getDriver().getCurrentLocation() == null) {
            return;
        }

        publish(
                riderChannel(ride),
                "driver-location",
                new DriverLocationDto(
                        ride.getId(),
                        GeometryUtils.toLocationDto(
                                ride.getDriver().getCurrentLocation()
                        )
                )
        );
    }

    private Channel riderChannel(Ride ride) {
        return new Channel(Audience.RIDER, ride.getRider().getUser().getId());
    }

    private Channel driverChannel(Driver driver) {
        return new Channel(Audience.DRIVER, driver.getUser().getId());
    }

    private void publish(Channel channel, String name, Object data) {
        eventPublisher.publishEvent(new LiveUpdate(channel, name, data));
    }
}
