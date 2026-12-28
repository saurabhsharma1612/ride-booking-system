package com.saurabh.ridebooking.configs;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * @param driverResponseTimeout how long a driver has to accept a request before
 *                              it is offered to another driver
 * @param maxWait               how long to keep looking for a driver before the
 *                              request expires
 */
@ConfigurationProperties(prefix = "ride.request")
public record RideRequestProperties(
        @DefaultValue("30s") Duration driverResponseTimeout,
        @DefaultValue("5m") Duration maxWait
) {

    public RideRequestProperties {
        if (!driverResponseTimeout.isPositive() || !maxWait.isPositive()) {
            throw new IllegalArgumentException(
                    "Ride request time limits must be greater than zero"
            );
        }
    }
}
