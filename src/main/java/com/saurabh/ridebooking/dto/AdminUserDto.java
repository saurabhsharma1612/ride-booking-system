package com.saurabh.ridebooking.dto;

import com.saurabh.ridebooking.entities.enums.Role;

import java.util.Set;

/** A user as an admin sees them in a list. */
public record AdminUserDto(
        long id,
        String name,
        String email,
        Set<Role> roles
) {
}
