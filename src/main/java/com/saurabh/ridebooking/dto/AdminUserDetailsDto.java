package com.saurabh.ridebooking.dto;

import com.saurabh.ridebooking.entities.enums.Role;

import java.util.Set;

/** One user as an admin sees them. Values that don't apply to them are null. */
public record AdminUserDetailsDto(
        long id,
        String name,
        String email,
        Set<Role> roles,
        Double riderRating,
        Double driverRating,
        Boolean driverAvailable,
        Double walletBalance
) {
}
