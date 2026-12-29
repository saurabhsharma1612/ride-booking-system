# Put the backend online

This folder runs the backend on one Linux server with Docker: the backend itself, a PostgreSQL database with PostGIS, and [Caddy](https://caddyserver.com), which handles HTTPS. It works on Intel, AMD and Arm servers from any hosting service.

## What you need

- A server with at least 2 GB of memory and [Docker](https://docs.docker.com/engine/install/) installed. The first start builds the backend on it.
- Ports 80 and 443 open to the internet. Some services have their own firewall page for this.
- A name that points to the server's IP address. Your own domain works, and so does a free one from [DuckDNS](https://www.duckdns.org).

## Start it

On the server:

```bash
git clone https://github.com/saurabhsharma1612/ride-booking-system.git
cd ride-booking-system/deploy
cp .env.example .env
nano .env                       # fill in DOMAIN, DB_PASSWORD and JWT_SECRET
docker compose up --build -d
```

After a few minutes, `https://your-domain/actuator/health` answers `{"status":"UP"}`, possibly with a list of groups. Caddy gets the certificate on its own and renews it.

If it doesn't answer, run `docker compose logs`. A certificate error usually means that the name doesn't point to this server yet, or that port 80 or 443 is closed.

## Use it from the app

Enter the full address in the Android app, such as `https://your-domain`. Without `https://`, the app assumes an unencrypted server on your Wi-Fi.

The server uses the `prod` profile, so some things differ from your PC:

- The test accounts don't exist, so **Test rider** and **Test driver** don't work. Sign up twice instead, and make one account a driver.
- Wallet top-ups are off, because no payment provider is connected. Pay for rides with cash.
- Drivers have 30 seconds to accept a request.

## Look after it

Run these in this folder:

```bash
git pull && docker compose up --build -d     # update to the newest version
docker compose logs -f backend               # follow the backend's log

# Back up the database. Keep copies somewhere other than this server.
docker compose exec -T db pg_dump -U postgres -Fc ride_booking_db > backup.dump

# Put a backup back. This replaces the current data.
docker compose stop backend
docker compose exec -T db pg_restore -U postgres -d ride_booking_db --clean --if-exists < backup.dump
docker compose start backend
```

- `docker compose down` keeps the data. Adding `-v` deletes it.
- The database takes its password from `.env` only the first time it starts. Changing it there later locks the backend out.
- To log everyone out, for example after a leak, change `JWT_SECRET`, start the server again with `docker compose up -d`, and run `docker compose exec db psql -U postgres -d ride_booking_db -c 'DELETE FROM login_session'`.
- To make an account an [admin](../README.md#admin), put its email in this command:

  ```bash
  docker compose exec db psql -U postgres -d ride_booking_db -c "INSERT INTO user_roles (user_id, roles) SELECT id, 'ADMIN' FROM app_user WHERE email = 'you@example.com'"
  ```

## Use another kind of hosting

The `Dockerfile` in the main folder runs the backend on its own, for services that provide the database and HTTPS. Use `/actuator/health` as the health check and set:

| Variable | Value |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://host:5432/database`. The database needs PostGIS: run `CREATE EXTENSION postgis;` in it once. Many services also need `?sslmode=require` at the end. |
| `DB_USERNAME` | Database user, `postgres` if left out |
| `DB_PASSWORD` | Its password |
| `JWT_SECRET` | From `openssl rand -base64 32` |
| `PORT` | Port to listen on, 8080 if left out. Many services set it themselves. |
| `TZ` | Clock for ride times, such as `Asia/Kolkata` |

Run a single copy, because [live updates](../README.md#live-updates-1) only reach users connected to the same one.

## Before strangers use it

This setup is meant for you and people you know. Still missing for a public launch:

- A limit on login attempts and sign-ups, email checks and password reset.
- [Your own routing server](../README.md#road-distance) and a map service. The public ones used now are for light use only.
- Real payments.
- An app signed with a private key that refuses unencrypted connections.
