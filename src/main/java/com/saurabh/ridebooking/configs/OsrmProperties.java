package com.saurabh.ridebooking.configs;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * @param baseUrl        address of the OSRM routing server
 * @param userAgent      name this application gives itself when calling the server
 * @param connectTimeout how long to wait for a connection
 * @param readTimeout    how long to wait for a response
 * @param fallbackFactor multiplied by the straight-line distance to estimate the
 *                       road distance when the server gives no usable answer
 */
@ConfigurationProperties(prefix = "osrm")
public record OsrmProperties(
        @DefaultValue("https://router.project-osrm.org") String baseUrl,
        @DefaultValue("ride-booking-backend") String userAgent,
        @DefaultValue("1s") Duration connectTimeout,
        @DefaultValue("2s") Duration readTimeout,
        @DefaultValue("1.3") double fallbackFactor
) {

    public OsrmProperties {
        if (baseUrl.isBlank()) {
            throw new IllegalArgumentException(
                    "OSRM base URL must not be blank"
            );
        }

        if (!Double.isFinite(fallbackFactor) || fallbackFactor < 1) {
            throw new IllegalArgumentException(
                    "OSRM fallback factor must be a finite number of at least 1"
            );
        }

        baseUrl = baseUrl.strip().replaceAll("/+$", "");
    }
}
