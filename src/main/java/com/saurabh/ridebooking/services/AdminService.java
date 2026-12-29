package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.AdminUserDetailsDto;
import com.saurabh.ridebooking.dto.AdminUserDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.entities.enums.Role;

public interface AdminService {

    PageResponseDto<AdminUserDto> getUsers(String search, Role role, int page, int size);

    AdminUserDetailsDto getUser(long userId);

    PageResponseDto<RideDto> getRides(RideStatus status, Long userId, int page, int size);

    RideDto getRide(long rideId);
}
