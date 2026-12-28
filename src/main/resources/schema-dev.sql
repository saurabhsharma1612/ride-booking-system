-- =========================================================
-- Development/Test Schema Adjustments
-- =========================================================

-- RideRequestStatus includes ASSIGNED and EXPIRED in the application.
-- Hibernate ddl-auto=update does not reliably update the
-- existing PostgreSQL CHECK constraint when enum values change.

ALTER TABLE ride_request
DROP CONSTRAINT IF EXISTS ride_request_ride_request_status_check;

ALTER TABLE ride_request
    ADD CONSTRAINT ride_request_ride_request_status_check
        CHECK (
            ride_request_status IN (
                                    'PENDING',
                                    'ASSIGNED',
                                    'CANCELLED',
                                    'CONFIRMED',
                                    'EXPIRED'
                )
            );