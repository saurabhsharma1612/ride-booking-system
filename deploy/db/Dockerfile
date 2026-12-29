# The ready-made postgis/postgis image doesn't run on Arm servers, so add
# PostGIS to the official PostgreSQL image, which runs on both kinds.
FROM postgres:16-bookworm
RUN apt-get update \
    && apt-get install -y --no-install-recommends postgresql-16-postgis-3 \
    && rm -rf /var/lib/apt/lists/*
# Runs once, when the database is first created
RUN echo 'CREATE EXTENSION IF NOT EXISTS postgis;' > /docker-entrypoint-initdb.d/postgis.sql
