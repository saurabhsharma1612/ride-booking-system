package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.configs.OsrmProperties;
import com.saurabh.ridebooking.dto.LocationDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.strategies.impl.RideFareDefaultFareCalculationStrategy;
import com.saurabh.ridebooking.utils.GeometryUtils;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DistanceServiceOSRMImplTest {

    private static final LocationDto PICKUP = new LocationDto(12.97, 77.59);
    private static final LocationDto DROP = new LocationDto(12.93, 77.62);
    private static final double STRAIGHT_LINE_KM = 5.51;
    private static final double FALLBACK_KM = STRAIGHT_LINE_KM * 1.3;
    private static final double TOLERANCE = 0.02;

    private final GeometryFactory geometryFactory = new GeometryFactory();
    private final AtomicReference<String> requestedUri = new AtomicReference<>();
    private final AtomicReference<String> userAgent = new AtomicReference<>();
    private final AtomicReference<String> acceptEncoding = new AtomicReference<>();
    private final CountDownLatch testFinished = new CountDownLatch(1);

    private ExecutorService executor;
    private HttpServer server;

    @BeforeEach
    void startServer() throws Exception {
        executor = Executors.newCachedThreadPool();
        server = HttpServer.create(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0
        );
        server.setExecutor(executor);
        server.start();
    }

    @AfterEach
    void stopServer() {
        testFinished.countDown();
        server.stop(0);
        executor.shutdownNow();
    }

    @Test
    void returnsRoadDistanceInKilometres() {
        respondWith(200, """
                {"code":"Ok","routes":[{"distance":8250.0,"duration":900.5}],"waypoints":[]}
                """);

        assertEquals(8.25, distance(PICKUP, DROP), 1e-9);
        assertEquals(
                "/route/v1/driving/77.590000,12.970000;77.620000,12.930000?overview=false",
                requestedUri.get()
        );
        assertEquals("test-agent", userAgent.get());
    }

    @Test
    void doesNotAskForCompressedAnswers() {
        respondWith(200, "{\"code\":\"Ok\",\"routes\":[{\"distance\":8250.0}]}");

        distance(PICKUP, DROP);

        assertNull(acceptEncoding.get());
    }

    @Test
    void sendsTinyCoordinatesAsPlainDecimals() {
        respondWith(200, "{\"code\":\"Ok\",\"routes\":[{\"distance\":8250.0}]}");

        distance(new LocationDto(0.00001, -0.00002), PICKUP);

        assertEquals(
                "/route/v1/driving/-0.000020,0.000010;77.590000,12.970000?overview=false",
                requestedUri.get()
        );
    }

    @Test
    void chargesFareForRoadDistance() {
        respondWith(200, "{\"code\":\"Ok\",\"routes\":[{\"distance\":10000.0}]}");
        RideRequestDto request = new RideRequestDto();
        request.setPickupLocation(PICKUP);
        request.setDropLocation(DROP);

        double fare = new RideFareDefaultFareCalculationStrategy(
                service(), geometryFactory
        ).calculateFare(request);

        assertEquals(200.0, fare, 1e-9);
    }

    @Test
    void neverReturnsLessThanTheStraightLine() {
        respondWith(200, "{\"code\":\"Ok\",\"routes\":[{\"distance\":0}]}");

        assertEquals(STRAIGHT_LINE_KM, distance(PICKUP, DROP), TOLERANCE);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "400 | {\"code\":\"NoRoute\",\"message\":\"Impossible route\"}",
            "429 | Too many requests",
            "500 | {}",
            "200 | {\"code\":\"Ok\",\"routes\":[]}",
            "200 | {\"code\":\"Ok\",\"routes\":[{}]}",
            "200 | not json"
    })
    void estimatesWhenTheAnswerIsUnusable(int status, String body) {
        respondWith(status, body);

        assertEquals(FALLBACK_KM, distance(PICKUP, DROP), TOLERANCE);
    }

    @Test
    void estimatesWhenTheServerIsTooSlow() {
        server.createContext("/", exchange -> {
            try {
                testFinished.await();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });

        assertEquals(FALLBACK_KM, distance(PICKUP, DROP), TOLERANCE);
    }

    @Test
    void estimatesWhenTheServerIsUnreachable() {
        DistanceServiceOSRMImpl service = service();
        server.stop(0);

        assertEquals(
                FALLBACK_KM,
                service.calculateDistance(point(PICKUP), point(DROP)),
                TOLERANCE
        );
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.9, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsInvalidFallbackFactor(double factor) {
        assertThrows(
                IllegalArgumentException.class,
                () -> properties("http://localhost", factor)
        );
    }

    private void respondWith(int status, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        server.createContext("/", exchange -> {
            requestedUri.set(exchange.getRequestURI().toString());
            userAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            acceptEncoding.set(
                    exchange.getRequestHeaders().getFirst("Accept-Encoding")
            );
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private double distance(LocationDto src, LocationDto dest) {
        return service().calculateDistance(point(src), point(dest));
    }

    private DistanceServiceOSRMImpl service() {
        // The trailing slash checks that the address is tidied up.
        return new DistanceServiceOSRMImpl(properties(
                "http://localhost:" + server.getAddress().getPort() + "/", 1.3
        ));
    }

    private OsrmProperties properties(String baseUrl, double fallbackFactor) {
        return new OsrmProperties(
                baseUrl,
                "test-agent",
                Duration.ofMillis(500),
                Duration.ofMillis(500),
                fallbackFactor
        );
    }

    private Point point(LocationDto location) {
        return GeometryUtils.toPoint(location, geometryFactory);
    }
}
