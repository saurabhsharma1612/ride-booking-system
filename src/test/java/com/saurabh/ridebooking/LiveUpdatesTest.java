package com.saurabh.ridebooking;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs whole rides over HTTP while the rider and drivers listen for updates.
 * The users are new and far out at sea, so other drivers in the database are
 * never offered these rides, and everything is deleted afterwards.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                // Nothing listens here, so fares use the estimate straight away
                "osrm.base-url=http://localhost:1",
                "live-updates.heartbeat-interval=200ms"
        }
)
@ActiveProfiles("dev")
class LiveUpdatesTest {

    private static final String PICKUP = "{\"latitude\":-40.0,\"longitude\":-120.0}";
    private static final String DROP = "{\"latitude\":-40.01,\"longitude\":-120.01}";
    private static final String FURTHER = "{\"latitude\":-40.02,\"longitude\":-120.0}";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client = HttpClient.newHttpClient();
    private final List<String> emails = new ArrayList<>();
    private final List<Updates> open = new ArrayList<>();

    private String rider;
    private String driver;

    @BeforeEach
    void setUp() throws Exception {
        rider = signUp();
        driver = signUpDriver(PICKUP);
    }

    @AfterEach
    void deleteTestUsers() {
        open.forEach(Updates::close);

        String users = "(SELECT id FROM app_user WHERE email = ANY (?))";
        String rides = "(SELECT id FROM ride WHERE rider_id IN"
                + " (SELECT id FROM rider WHERE user_id IN " + users + "))";
        String requests = "(SELECT id FROM ride_request WHERE rider_id IN"
                + " (SELECT id FROM rider WHERE user_id IN " + users + "))";

        for (String target : List.of(
                "wallet_transaction WHERE ride_id IN " + rides,
                "payment WHERE ride_id IN " + rides,
                "ride WHERE id IN " + rides,
                "ride_request_unresponsive_driver WHERE ride_request_id IN " + requests,
                "ride_request WHERE id IN " + requests,
                "wallet WHERE user_id IN " + users,
                "rider WHERE user_id IN " + users,
                "driver WHERE user_id IN " + users,
                "user_roles WHERE user_id IN " + users,
                "app_user WHERE id IN " + users
        )) {
            jdbcTemplate.update(
                    "DELETE FROM " + target,
                    statement -> statement.setArray(
                            1,
                            statement.getConnection().createArrayOf(
                                    "text",
                                    emails.toArray()
                            )
                    )
            );
        }
    }

    @Test
    void bothSidesFollowARideFromRequestToEnd() throws Exception {
        Updates riderUpdates = listen("/rider/updates", rider);
        Updates driverUpdates = listen("/driver/updates", driver);
        assertTrue(riderUpdates.next("current-state").get("rides").isEmpty());
        assertTrue(driverUpdates.next("current-state").get("rideRequests").isEmpty());

        long requestId = requestRide();
        assertRequest(riderUpdates, requestId, "ASSIGNED");
        assertRequest(driverUpdates, requestId, "ASSIGNED");

        long rideId = put(driver, "/driver/ride-requests/" + requestId + "/accept", "")
                .get("id").asLong();
        assertRequest(riderUpdates, requestId, "CONFIRMED");
        JsonNode riderRide = riderUpdates.next("ride");
        assertEquals("CONFIRMED", riderRide.get("rideStatus").asString());
        String otp = riderRide.get("otp").asString();
        assertEquals(6, otp.length());
        assertLocation(riderUpdates, rideId, -40.0);

        assertRide(driverUpdates, rideId, "CONFIRMED");

        put(driver, "/driver/location", FURTHER);
        assertLocation(riderUpdates, rideId, -40.02);

        // Connecting again in the middle of a ride shows where things stand.
        JsonNode state = listen("/rider/updates", rider).next("current-state");
        assertEquals(otp, state.get("rides").get(0).get("otp").asString());
        assertEquals(-40.02, state.get("driverLocations").get(0)
                .get("location").get("latitude").asDouble());
        JsonNode driverState = listen("/driver/updates", driver).next("current-state");
        assertEquals(rideId, driverState.get("rides").get(0).get("id").asLong());

        put(driver, "/driver/rides/" + rideId + "/start", "{\"otp\":\"" + otp + "\"}");
        assertTrue(assertRide(riderUpdates, rideId, "ONGOING").get("otp").isNull());
        assertRide(driverUpdates, rideId, "ONGOING");

        put(driver, "/driver/rides/" + rideId + "/end", "");
        assertRide(riderUpdates, rideId, "ENDED");
        assertRide(driverUpdates, rideId, "ENDED");

        // The rider can't follow the driver once the ride is over.
        put(driver, "/driver/location", PICKUP);
        riderUpdates.assertQuiet();

        open.stream().filter(updates -> updates.path.startsWith("/driver"))
                .forEach(updates -> assertFalse(
                        updates.received.toString().contains(otp),
                        "The driver was sent the OTP"
                ));
    }

    @Test
    void driversHearWhenAnOfferMovesOrIsCancelled() throws Exception {
        String nextDriver = signUpDriver(FURTHER);
        Updates riderUpdates = listen("/rider/updates", rider);
        Updates driverUpdates = listen("/driver/updates", driver);
        Updates nextDriverUpdates = listen("/driver/updates", nextDriver);
        riderUpdates.next("current-state");
        driverUpdates.next("current-state");
        nextDriverUpdates.next("current-state");

        long requestId = requestRide();
        assertRequest(riderUpdates, requestId, "ASSIGNED");
        assertRequest(driverUpdates, requestId, "ASSIGNED");
        nextDriverUpdates.assertQuiet();

        put(driver, "/driver/ride-requests/" + requestId + "/decline", "");
        assertWithdrawn(driverUpdates, requestId);
        assertRequest(nextDriverUpdates, requestId, "ASSIGNED");

        put(rider, "/rider/ride/request/" + requestId + "/cancel", "");
        // The move between drivers wasn't a change for the rider.
        assertRequest(riderUpdates, requestId, "CANCELLED");
        assertWithdrawn(nextDriverUpdates, requestId);
        driverUpdates.assertQuiet();
    }

    @Test
    void theRiderHearsWhenTheDriverCancels() throws Exception {
        long requestId = requestRide();
        long rideId = put(driver, "/driver/ride-requests/" + requestId + "/accept", "")
                .get("id").asLong();
        Updates riderUpdates = listen("/rider/updates", rider);
        Updates driverUpdates = listen("/driver/updates", driver);
        riderUpdates.next("current-state");
        driverUpdates.next("current-state");

        put(driver, "/driver/rides/" + rideId + "/cancel", "");

        assertTrue(assertRide(riderUpdates, rideId, "CANCELLED").get("otp").isNull());
        assertRequest(riderUpdates, requestId, "PENDING");
        assertRide(driverUpdates, rideId, "CANCELLED");
        driverUpdates.assertQuiet();
    }

    @Test
    void aFailedActionSendsNothing() throws Exception {
        long requestId = requestRide();
        long rideId = put(driver, "/driver/ride-requests/" + requestId + "/accept", "")
                .get("id").asLong();
        Updates riderUpdates = listen("/rider/updates", rider);
        riderUpdates.next("current-state");

        assertEquals(400, send(driver, "PUT", "/driver/rides/" + rideId + "/start",
                "{\"otp\":\"000000\"}").statusCode());
        assertEquals(409, send(driver, "PUT", "/driver/rides/" + rideId + "/end", "")
                .statusCode());

        riderUpdates.assertQuiet();
    }

    @Test
    void updatesNeedTheRightLogin() throws Exception {
        assertEquals(403, send(null, "GET", "/rider/updates", "").statusCode());
        assertEquals(403, send(rider, "GET", "/driver/updates", "").statusCode());
    }

    @Test
    void loggingOutEndsTheUpdatesOfThatLogin() throws Exception {
        String login = "{\"email\":\"" + emails.getFirst()
                + "\",\"password\":\"Password@1\"}";
        JsonNode other = json.readTree(
                send(null, "POST", "/auth/login", login).body()
        );
        Updates staying = listen("/rider/updates", rider);
        Updates leaving = listen("/rider/updates", other.get("accessToken").asString());
        staying.next("current-state");
        leaving.next("current-state");

        assertEquals(204, send(null, "POST", "/auth/logout",
                "{\"refreshToken\":\"" + other.get("refreshToken").asString() + "\"}")
                .statusCode());

        leaving.thread.join(5000);
        assertFalse(leaving.thread.isAlive(), "Still open after logging out");
        assertRequest(staying, requestRide(), "ASSIGNED");
    }

    @Test
    void onlyTheNewestConnectionsStayOpen() throws Exception {
        List<Updates> connections = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            connections.add(listen("/rider/updates", rider));
            connections.getLast().next("current-state");
        }

        connections.getFirst().thread.join(5000);
        assertFalse(connections.getFirst().thread.isAlive(), "The oldest is still open");

        long requestId = requestRide();
        for (Updates updates : connections.subList(1, 6)) {
            assertRequest(updates, requestId, "ASSIGNED");
        }
    }

    private void assertRequest(Updates updates, long id, String status) throws Exception {
        JsonNode request = updates.next("ride-request");
        assertEquals(id, request.get("id").asLong());
        assertEquals(status, request.get("rideRequestStatus").asString());
    }

    private JsonNode assertRide(Updates updates, long id, String status) throws Exception {
        JsonNode ride = updates.next("ride");
        assertEquals(id, ride.get("id").asLong());
        assertEquals(status, ride.get("rideStatus").asString());
        if (updates.path.startsWith("/driver")) {
            assertNull(ride.get("otp"));
        }
        return ride;
    }

    private void assertLocation(Updates updates, long rideId, double latitude)
            throws Exception {
        JsonNode update = updates.next("driver-location");
        assertEquals(rideId, update.get("rideId").asLong());
        assertEquals(latitude, update.get("location").get("latitude").asDouble());
    }

    private void assertWithdrawn(Updates updates, long requestId) throws Exception {
        assertEquals(
                "{\"rideRequestId\":" + requestId + "}",
                updates.next("offer-withdrawn").toString()
        );
    }

    private long requestRide() throws Exception {
        HttpResponse<String> response = send(rider, "POST", "/rider/ride/request",
                "{\"pickupLocation\":" + PICKUP + ",\"dropLocation\":" + DROP
                        + ",\"paymentMethod\":\"CASH\"}");
        assertEquals(201, response.statusCode(), response.body());
        return json.readTree(response.body()).get("id").asLong();
    }

    private String signUpDriver(String location) throws Exception {
        String token = signUp();
        HttpResponse<String> response = send(token, "POST", "/auth/driver/onboard",
                "{\"currentLocation\":" + location + "}");
        assertEquals(2, response.statusCode() / 100, response.body());
        return token;
    }

    private String signUp() throws Exception {
        String email = "live-" + UUID.randomUUID() + "@example.com";
        emails.add(email);
        String login = "\"email\":\"" + email + "\",\"password\":\"Password@1\"}";
        HttpResponse<String> response =
                send(null, "POST", "/auth/signup", "{\"name\":\"Live\"," + login);
        assertEquals(2, response.statusCode() / 100, response.body());
        response = send(null, "POST", "/auth/login", "{" + login);
        return json.readTree(response.body()).get("accessToken").asString();
    }

    private JsonNode put(String token, String path, String body) throws Exception {
        HttpResponse<String> response = send(token, "PUT", path, body);
        assertEquals(2, response.statusCode() / 100, response.body());
        return response.body().isEmpty() ? null : json.readTree(response.body());
    }

    private HttpResponse<String> send(
            String token, String method, String path, String body
    ) throws Exception {
        return client.send(
                request(token, path)
                        .header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private HttpRequest.Builder request(String token, String path) {
        HttpRequest.Builder request =
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        return token == null ? request : request.header("Authorization", "Bearer " + token);
    }

    private Updates listen(String path, String token) throws Exception {
        HttpResponse<Stream<String>> response = client.send(
                request(token, path).header("Accept", "text/event-stream").build(),
                HttpResponse.BodyHandlers.ofLines()
        );
        assertEquals(200, response.statusCode());
        Updates updates = new Updates(path, response.body());
        open.add(updates);
        return updates;
    }

    private record Update(String name, String data) {
    }

    private final class Updates {

        private final String path;
        private final Stream<String> lines;
        private final Thread thread;
        private final BlockingQueue<Update> waiting = new LinkedBlockingQueue<>();
        private final List<Update> received = new ArrayList<>();

        private Updates(String path, Stream<String> lines) {
            this.path = path;
            this.lines = lines;
            this.thread = Thread.ofVirtual().start(this::read);
        }

        private void read() {
            String[] name = new String[1];
            try {
                lines.forEach(line -> {
                    if (line.startsWith("event:")) {
                        name[0] = line.substring(6);
                    } else if (line.startsWith("data:")) {
                        waiting.add(new Update(name[0], line.substring(5)));
                    } else if (line.startsWith(":")) {
                        waiting.add(new Update("keep-alive", ""));
                    }
                });
            } catch (RuntimeException ex) {
                // The test closed the connection.
            }
        }

        private JsonNode next(String expectedName) throws Exception {
            Update update;
            do {
                update = waiting.poll(10, TimeUnit.SECONDS);
                assertNotNull(update, "No " + expectedName + " update on " + path);
            } while (update.name().equals("keep-alive"));
            received.add(update);
            assertEquals(expectedName, update.name(), update.data());
            return json.readTree(update.data());
        }

        // Updates are sent in order, so two keep-alives in a row with nothing
        // in between show that nothing else was waiting.
        private void assertQuiet() throws InterruptedException {
            for (int i = 0; i < 3; i++) {
                Update update = waiting.poll(10, TimeUnit.SECONDS);
                assertNotNull(update, "The connection stopped on " + path);
                assertEquals("keep-alive", update.name(), update.data());
            }
        }

        private void close() {
            lines.close();
        }
    }
}
