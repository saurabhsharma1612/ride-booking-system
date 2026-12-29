package com.saurabh.ridebooking.entities.enums;

import java.util.Set;

public enum RideStatus {
    CANCELLED, CONFIRMED, ONGOING, ENDED;

    /** A driver with a ride in one of these statuses is busy. */
    public static final Set<RideStatus> ACTIVE = Set.of(CONFIRMED, ONGOING);
}
