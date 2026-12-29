package com.saurabh.ridebooking.configs;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * @param heartbeatInterval how long a connection may be silent before a comment
 *                          is sent to keep it open
 * @param maxConnectionTime how long a connection lasts before the app has to
 *                          connect again, which checks the login again
 */
@ConfigurationProperties(prefix = "live-updates")
public record LiveUpdateProperties(
        @DefaultValue("15s") Duration heartbeatInterval,
        @DefaultValue("30m") Duration maxConnectionTime
) {

    public LiveUpdateProperties {
        if (!heartbeatInterval.isPositive() || !maxConnectionTime.isPositive()) {
            throw new IllegalArgumentException(
                    "Live update time limits must be greater than zero"
            );
        }
    }
}
