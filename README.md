# Ride Booking System

A REST API for booking rides, built with Spring Boot and PostgreSQL. Riders request a ride, nearby drivers are offered it one at a time, and the fare is paid in cash or from an in-app wallet.

The project is in development. An [Android app](android/README.md) for trying it out is in the `android` folder. No real payment provider is connected yet.

## Features

- **Accounts:** signup, login with JWT, token refresh and logout, and separate rider and driver roles. A rider can also become a driver.
- **Admin:** admins can look up users and rides through the API.
- **Driver matching:** finds the nearest or the highest-rated driver using PostGIS. A request that is declined or isn't answered in time moves to the next driver.
- **Fares:** based on road distance, with optional surge pricing. Riders can see an estimate before they request a ride.
- **Ride OTP:** the driver needs the rider's 6-digit code to start the ride, and has 5 attempts to enter it.
- **Live updates:** riders and drivers get ride changes as they happen, and the rider can follow the driver's location.
- **Payments:** cash or wallet. The app keeps a commission on wallet fares and pays the rest to the driver.
- **Ratings:** riders and drivers rate each other after a ride.

**Built with:** Java 21, Spring Boot 4, Spring Security, Spring Data JPA, Hibernate Spatial, PostgreSQL with PostGIS, and Maven.

## Getting started

You need Java 21 and either Docker or your own PostgreSQL with PostGIS. Maven is included through the wrapper.

### 1. Get the code

```bash
git clone https://github.com/saurabhsharma1612/ride-booking-system.git
cd ride-booking-system
```

### 2. Start the database

With Docker:

```bash
docker run --name ride-booking-postgis -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=ride_booking_db -p 5432:5432 -d postgis/postgis:16-3.4
```

With your own PostgreSQL, create a database called `ride_booking_db` and run `CREATE EXTENSION postgis;` in it. The app connects to `localhost:5432` as the user `postgres`.

The app creates its tables when it starts.

### 3. Run the app

Two environment variables are required:

| Variable | Value |
| --- | --- |
| `DB_PASSWORD` | Password of the database user |
| `JWT_SECRET` | Base64 text that decodes to at least 32 random bytes. It signs the login tokens, so keep it private. |

`DB_URL`, `DB_USERNAME` and `PORT` are optional and change the database address, the database user and the app's port.

The commands below generate a new `JWT_SECRET` each time. With a new value, API clients have to get a new access token. The Android app does that by itself.

**Windows (PowerShell)**

```powershell
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
$env:DB_PASSWORD = "postgres"
$env:SPRING_PROFILES_ACTIVE = "dev"
.\mvnw.cmd spring-boot:run
```

**Linux or macOS**

```bash
export JWT_SECRET=$(openssl rand -base64 32)
export DB_PASSWORD=postgres
export SPRING_PROFILES_ACTIVE=dev
sh mvnw spring-boot:run
```

The API is then available at `http://localhost:8080`.

### Test accounts

The `dev` profile adds three accounts, turns on simulated wallet top-ups and gives drivers longer to accept a request. Each start resets the passwords, the rider's and driver's ratings, the rider's wallet balance, and the driver's location and availability. Use this profile for development only.

| Role | Email | Password |
| --- | --- | --- |
| Rider, with 1000 in the wallet | `rider.test@example.com` | `Rider@123` |
| Driver, in central Bengaluru | `driver.test@example.com` | `Driver@123` |
| Admin | `admin.test@example.com` | `Admin@123` |

## Try a ride

Use any API client, such as Postman. Log in as the test rider and the test driver, then send its token with every request as `Authorization: Bearer <accessToken>`.

1. **Log in** with `POST /auth/login`. The response contains the `accessToken`, valid for one hour, and a `refreshToken` to get the next one with.

   ```json
   { "email": "rider.test@example.com", "password": "Rider@123" }
   ```

2. **Rider requests a ride** with `POST /rider/ride/request`. The response contains the request's `id` and the fare.

   ```json
   {
     "pickupLocation": { "latitude": 12.9716, "longitude": 77.5946 },
     "dropLocation": { "latitude": 12.9352, "longitude": 77.6245 },
     "paymentMethod": "WALLET"
   }
   ```

3. **Driver accepts it** with `PUT /driver/ride-requests/{rideRequestId}/accept`. The response contains the ride's `id`, which is separate from the request's.
4. **Rider reads the OTP** from `GET /rider/rides`.
5. **Driver starts the ride** with `PUT /driver/rides/{rideId}/start`, using the rider's code.

   ```json
   { "otp": "123456" }
   ```

6. **Driver ends the ride** with `PUT /driver/rides/{rideId}/end`. The fare is paid at this point.
7. **Both leave a rating** with the `rate-driver` and `rate-rider` endpoints below.

To watch the updates arrive, open `GET /rider/updates` and `GET /driver/updates` in two extra Postman tabs before step 2, each with that account's token. Both stay open and list every change while you follow the steps. During the ride, send `PUT /driver/location` as the driver to see the location reach the rider. In a terminal, use `curl -N -H "Authorization: Bearer <accessToken>" http://localhost:8080/rider/updates` (`curl.exe` in PowerShell).

## Put it online

[`deploy`](deploy/README.md) runs the backend, the database and HTTPS on one server with Docker. The `Dockerfile` also runs the backend on its own, on services that provide the database.

Both use the `prod` profile, which has no test accounts and no simulated top-ups. `GET /actuator/health` is public and says whether the app is up.

## API

### Accounts

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| POST | `/auth/signup` | Public | Create a rider account with `name`, `email` and `password` (8 to 72 characters) |
| POST | `/auth/login` | Public | Get an access token, valid for 1 hour, and a refresh token |
| POST | `/auth/refresh` | Public | Exchange a `refreshToken` for a new access token and a new refresh token |
| POST | `/auth/logout` | Public | End the login that the `refreshToken` belongs to. Both of its tokens stop working at once. |
| POST | `/auth/driver/onboard` | Rider | Also become a driver. Send `currentLocation` with `latitude` and `longitude`. |

### Rider

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/rider/profile` | View your profile |
| POST | `/rider/ride/estimate` | Get the `fare` for a `pickupLocation` and `dropLocation` without requesting a ride |
| POST | `/rider/ride/request` | Request a ride. `paymentMethod` is `CASH` or `WALLET`. |
| GET | `/rider/ride/request/{rideRequestId}` | Check the status of a request |
| PUT | `/rider/ride/request/{rideRequestId}/cancel` | Cancel a request before a driver accepts it |
| GET | `/rider/rides` | List your rides, including the OTP of a ride that hasn't started |
| PUT | `/rider/rides/{rideId}/cancel` | Cancel an accepted ride before it starts |
| PUT | `/rider/rides/{rideId}/rate-driver?rating=5` | Rate the driver from 1 to 5 after the ride |

### Driver

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/driver/profile` | View your profile |
| PUT | `/driver/online` | Start getting requests again |
| PUT | `/driver/offline` | Stop getting requests. Not possible during a ride. |
| PUT | `/driver/location` | Update your location. Send `latitude` and `longitude`. |
| GET | `/driver/ride-requests` | See the request currently offered to you |
| PUT | `/driver/ride-requests/{rideRequestId}/accept` | Accept the request |
| PUT | `/driver/ride-requests/{rideRequestId}/decline` | Decline the request, which passes it to the next driver |
| GET | `/driver/rides` | List your rides |
| PUT | `/driver/rides/{rideId}/start` | Start the ride with the rider's `otp`. After 5 wrong codes the ride can't be started, only cancelled. |
| PUT | `/driver/rides/{rideId}/cancel` | Cancel an accepted ride before it starts. The rider's request goes to another driver. |
| PUT | `/driver/rides/{rideId}/end` | End the ride and take payment |
| PUT | `/driver/rides/{rideId}/rate-rider?rating=5` | Rate the rider from 1 to 5 after the ride |

### Wallet

Available to riders and drivers.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/wallet` | View your balance and any unpaid amount |
| GET | `/wallet/transactions` | List your transactions, newest first |
| POST | `/wallet/top-up` | Add credit with an `amount` from 1 to 10000. No money is charged. Only works in the `dev` profile. |

The ride and transaction lists accept `page` (from 0) and `size` (1 to 100, default 10).

### Admin

Only for accounts with the `ADMIN` role. These endpoints only read, and never show passwords or ride OTPs.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/admin/users` | List users, newest first. `search` looks in names and emails, and `role` is `USER`, `DRIVER` or `ADMIN`. |
| GET | `/admin/users/{userId}` | View one user with their ratings, wallet balance and whether they are available as a driver |
| GET | `/admin/rides` | List rides, newest first. Filter by `status`, and by `userId` for the rides someone took or drove. |
| GET | `/admin/rides/{rideId}` | View one ride |

The lists accept `page` and `size` like the others. All filters are optional, for example `/admin/rides?status=ONGOING&userId=3`.

Nobody can sign up as an admin. To make an existing account one, run this in the database:

```sql
INSERT INTO user_roles (user_id, roles)
SELECT id, 'ADMIN' FROM app_user WHERE email = 'you@example.com';
```

### Live updates

| Method | Path | Access | Purpose |
| --- | --- | --- | --- |
| GET | `/rider/updates` | Rider | Follow your requests, rides and driver |
| GET | `/driver/updates` | Driver | Follow the requests offered to you and your rides |

These use [server-sent events](https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events): the response stays open and each change arrives as an event with a name and JSON data. Send the token in the `Authorization` header, as with every other request. A browser's built-in `EventSource` can't do that, so a web app needs `fetch` or a library based on it.

| Event | Sent to | Data |
| --- | --- | --- |
| `current-state` | Both, once on connecting | `rideRequests` and `rides` in progress. Riders also get `driverLocations`. |
| `ride-request` | Rider | The request, when its status changes |
| `ride-request` | Driver | A request that is now offered to you |
| `offer-withdrawn` | Driver | The `rideRequestId` of an offer you no longer have, because you declined it, went offline or ran out of time, or the rider cancelled |
| `ride` | Both | The ride, when its status changes. Only the rider's copy has the `otp`. |
| `driver-location` | Rider | `rideId` and `location`, when a driver accepts and each time they send their location until the ride ends |

Requests and rides have the same fields as in the other endpoints.

The app should connect again whenever the connection ends, and replace what it shows with the new `current-state`. A request or ride that is no longer in it has finished. Connections end after 30 minutes so that the login is checked again. Each user can have 5 open as a rider and 5 as a driver, and opening another closes the oldest.

### Statuses

- **Ride request:** `PENDING` while looking for a driver, `ASSIGNED` when offered to one, then `CONFIRMED` when accepted, `EXPIRED` if nobody accepts, or `CANCELLED` if the rider cancels first. If the driver cancels the ride, a `CONFIRMED` request goes back to `PENDING` or `ASSIGNED`.
- **Ride:** `CONFIRMED`, then `ONGOING`, then `ENDED`. A `CONFIRMED` ride can become `CANCELLED`.

### Errors

Errors have this form:

```json
{ "timestamp": "2026-01-01T10:00:00", "status": 400, "message": "Incorrect OTP. Attempts left: 4" }
```

| Status | Meaning |
| --- | --- |
| 400 | The request is invalid |
| 401 | Wrong email or password, or a refresh token that no longer works |
| 403 | You aren't allowed to do this. The response body is empty if the access token is missing, expired or logged out. |
| 404 | Not found |
| 409 | Not possible in the current state, such as rating a ride that hasn't ended |

## How it works

### Logins

Each login lasts until it is logged out or hasn't been refreshed for 30 days, and each phone has its own. When an access token expires, the app sends its refresh token to `/auth/refresh` and gets a new pair.

Always keep the newest refresh token. The one before it still works, in case an answer got lost on the way. If an even older one is used, somebody may have copied it, so that login ends and the user has to log in again.

| Property | Default | Meaning |
| --- | --- | --- |
| `jwt.expiration` | `1h` | How long an access token works |
| `jwt.refresh-expiration` | `30d` | How long a login lasts without being refreshed |

### Driver matching

A driver is offered one request at a time. If they decline, go offline or don't accept in time, the request goes to the next matching driver, and each driver is offered the same request only once. While no driver is free, the app keeps looking. When the wait limit is reached the request becomes `EXPIRED`, though a driver who already has the offer keeps their full time to accept it.

If a driver cancels a ride they accepted, the app looks for another driver for the same request, at the same fare and with the full wait limit again. The driver who cancelled is not offered it again. Cancelling is free for riders and drivers.

| Property | Default | Meaning |
| --- | --- | --- |
| `ride.matching-strategy` | `nearest` | `nearest` looks within 10 km of the pickup. `highest-rated` looks within 15 km. |
| `ride.request.driver-response-timeout` | `30s` (`2m` in the `dev` profile) | How long each driver has to accept |
| `ride.request.max-wait` | `5m` | How long to look for a driver before the request expires |
| `ride.request.check-interval` | `5s` | How often waiting requests are checked |

### Live updates

An update is sent only after its change is saved. Lines starting with `:` are keep-alives and can be ignored.

| Property | Default | Meaning |
| --- | --- | --- |
| `live-updates.heartbeat-interval` | `15s` | How long a connection can be quiet before a keep-alive is sent |
| `live-updates.max-connection-time` | `30m` | How long a connection lasts before the app has to connect again |

Connections are kept in memory, so updates only reach users connected to the same copy of the app. Running several copies would need a message broker between them.

### Fares and payments

The fare is 50 plus 15 per kilometre. Riders can ask for an estimate first, which is worked out in the same way. The fare is set when the ride is requested, so it can differ from the estimate if the routing server answers only one of the two.

A wallet ride can only be requested if the balance covers the fare and no earlier ride is unpaid. If the balance has dropped by the time the ride ends, the fare stays unpaid until the rider tops up.

| Property | Default | Meaning |
| --- | --- | --- |
| `ride.pricing-strategy` | `default` | `surge` multiplies every fare by the surge multiplier |
| `ride.surge-multiplier` | `1.5` | Multiplier for surge pricing |
| `ride.commission-percent` | `10` | Percentage of each wallet fare the app keeps |

### Road distance

Fares use the driving distance from an [OSRM](https://project-osrm.org) routing server. If the server can't be reached or finds no route, the distance is estimated as the straight line multiplied by `osrm.fallback-factor`, and a warning is logged.

| Property | Default | Meaning |
| --- | --- | --- |
| `osrm.base-url` | `https://router.project-osrm.org` | Server address. The `OSRM_BASE_URL` environment variable also sets it. |
| `osrm.user-agent` | `ride-booking-backend` | Name sent to the server with each request |
| `osrm.connect-timeout` | `1s` | Longest wait for a connection |
| `osrm.read-timeout` | `2s` | Longest wait for an answer |
| `osrm.fallback-factor` | `1.3` | Multiplier for the straight-line estimate |

The default is a public demo server, suitable for development only. Its [usage policy](https://routing.openstreetmap.de/about.html) allows at most one request per second, forbids heavy usage and requires OpenStreetMap attribution. It also receives each ride's pickup and drop-off coordinates. Before going live, run [your own OSRM server](https://github.com/Project-OSRM/osrm-backend) and set `OSRM_BASE_URL` to its address.

Change any of these properties in `src/main/resources/application.properties`.

### Existing databases

The `dev` profile updates the database to allow the `EXPIRED` status. An existing database used without that profile needs the constraint change in `src/main/resources/schema-dev.sql` applied once.

## Tests

Four test classes start the whole app, so the database must be running and both environment variables must be set. Three use the `dev` profile, which resets the test accounts. The live update tests also create their own users and delete them afterwards.

```bash
sh mvnw test
```

On Windows, use `.\mvnw.cmd test`.

GitHub also runs the tests on every pull request and on every push to `main`. The setup is in `.github/workflows/tests.yml`. When the backend or the `deploy` folder changes, `.github/workflows/deploy.yml` also starts the whole server setup and checks it with `deploy/smoke-test.sh`.
