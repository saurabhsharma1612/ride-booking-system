# ride-booking-system
Backend ride-booking application built with Spring Boot, PostgreSQL, and REST APIs.


## Road distance for fares

Fares use the driving distance from an [OSRM](https://project-osrm.org) routing server. If the server can't be reached or finds no route, the distance is estimated as the straight line multiplied by `osrm.fallback-factor`, and a warning is logged.

| Property | Default | Meaning |
| --- | --- | --- |
| `osrm.base-url` | `https://router.project-osrm.org` | Server address. The `OSRM_BASE_URL` environment variable also sets it. |
| `osrm.user-agent` | `ride-booking-backend` | Name sent to the server with each request |
| `osrm.connect-timeout` | `1s` | Longest wait for a connection |
| `osrm.read-timeout` | `2s` | Longest wait for an answer |
| `osrm.fallback-factor` | `1.3` | Multiplier for the straight-line estimate |

The default is a public demo server, suitable for development only. Its [usage policy](https://routing.openstreetmap.de/about.html) allows at most one request per second, forbids heavy usage and requires OpenStreetMap attribution. It also receives each ride's pickup and drop-off coordinates. Before going live, run [your own OSRM server](https://github.com/Project-OSRM/osrm-backend) and set `OSRM_BASE_URL` to its address.

## Unanswered ride requests

A driver is offered one request at a time. If they don't accept in time, the request goes to the next matching driver, and each driver is offered the same request only once. While no driver is free, the app keeps looking. When the wait limit is reached the request becomes `EXPIRED`, though a driver who already has the offer keeps their full time to accept it.

Riders can follow a request with `GET /rider/ride/request/{rideRequestId}`.

| Property | Default | Meaning |
| --- | --- | --- |
| `ride.request.driver-response-timeout` | `30s` (`2m` in the `dev` profile) | How long each driver has to accept |
| `ride.request.max-wait` | `5m` | How long to look for a driver before the request expires |
| `ride.request.check-interval` | `5s` | How often waiting requests are checked |

The `dev` profile updates the database to allow the `EXPIRED` status. An existing database used without that profile needs the constraint change in `schema-dev.sql` applied once.
