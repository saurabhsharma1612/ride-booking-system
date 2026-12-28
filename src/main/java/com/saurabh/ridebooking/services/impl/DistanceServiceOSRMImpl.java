package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.configs.OsrmProperties;
import com.saurabh.ridebooking.services.DistanceService;
import org.locationtech.jts.geom.Point;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;

/**
 * Asks an OSRM routing server for the road distance. If the server gives no
 * usable answer, the distance is estimated from the straight line instead, so a
 * routing outage does not stop riders from booking.
 */
@Service
public class DistanceServiceOSRMImpl implements DistanceService {

    private static final Logger log =
            LoggerFactory.getLogger(DistanceServiceOSRMImpl.class);

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double METRES_PER_KM = 1000.0;

    private final OsrmProperties properties;
    private final RestClient restClient;

    public DistanceServiceOSRMImpl(OsrmProperties properties) {
        this.properties = properties;

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                                .connectTimeout(properties.connectTimeout())
                                .build()
                );
        requestFactory.setReadTimeout(properties.readTimeout());
        // The public OSRM server can label gzip data as deflate, which then fails
        // to decompress. Answers are small, so ask for them uncompressed.
        requestFactory.enableCompression(false);

        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent())
                .build();
    }

    @Override
    public double calculateDistance(Point src, Point dest) {

        double straightLine = straightLineDistance(src, dest);
        OptionalDouble roadDistance = fetchRoadDistance(src, dest);

        if (roadDistance.isEmpty()) {
            return straightLine * properties.fallbackFactor();
        }

        // OSRM moves each point to its nearest known road, so points far from
        // any road can come back closer together than they really are.
        return Math.max(roadDistance.getAsDouble(), straightLine);
    }

    private OptionalDouble fetchRoadDistance(Point src, Point dest) {

        // OSRM expects longitude before latitude.
        URI uri = URI.create(String.format(
                Locale.ROOT,
                "%s/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=false",
                properties.baseUrl(),
                src.getX(), src.getY(),
                dest.getX(), dest.getY()
        ));

        try {
            RouteResponse response = restClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(RouteResponse.class);

            if (response != null
                    && "Ok".equals(response.code())
                    && response.routes() != null
                    && !response.routes().isEmpty()
                    && response.routes().getFirst().distance() != null) {

                return OptionalDouble.of(
                        response.routes().getFirst().distance() / METRES_PER_KM
                );
            }

            log.warn("OSRM returned no route, estimating the distance instead");

        } catch (RestClientResponseException ex) {
            log.warn(
                    "OSRM answered with status {}, estimating the distance instead",
                    ex.getStatusCode().value()
            );
        } catch (RestClientException ex) {
            // The exception message holds the rider's coordinates, so log only
            // the kind of failure.
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            log.warn(
                    "OSRM request failed ({}), estimating the distance instead",
                    cause.getClass().getSimpleName()
            );
        }

        return OptionalDouble.empty();
    }

    private static double straightLineDistance(Point src, Point dest) {

        double lat1 = Math.toRadians(src.getY());
        double lon1 = Math.toRadians(src.getX());

        double lat2 = Math.toRadians(dest.getY());
        double lon2 = Math.toRadians(dest.getX());

        double deltaLat = lat2 - lat1;
        double deltaLon = lon2 - lon1;

        double a =
                Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2)
                        + Math.cos(lat1)
                        * Math.cos(lat2)
                        * Math.sin(deltaLon / 2)
                        * Math.sin(deltaLon / 2);

        double c = 2 * Math.atan2(
                Math.sqrt(a),
                Math.sqrt(1 - a)
        );

        return EARTH_RADIUS_KM * c;
    }

    private record RouteResponse(String code, List<Route> routes) {
    }

    private record Route(Double distance) {
    }
}
