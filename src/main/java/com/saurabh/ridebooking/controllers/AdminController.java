package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.dto.AdminUserDetailsDto;
import com.saurabh.ridebooking.dto.AdminUserDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.entities.enums.Role;
import com.saurabh.ridebooking.services.AdminService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/users")
    public ResponseEntity<PageResponseDto<AdminUserDto>> getUsers(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) Role role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {

        return ResponseEntity.ok(
                adminService.getUsers(search, role, page, size)
        );
    }

    @GetMapping("/users/{userId}")
    public ResponseEntity<AdminUserDetailsDto> getUser(@PathVariable long userId) {

        return ResponseEntity.ok(adminService.getUser(userId));
    }

    @GetMapping("/rides")
    public ResponseEntity<PageResponseDto<RideDto>> getRides(
            @RequestParam(required = false) RideStatus status,
            @RequestParam(required = false) Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {

        return ResponseEntity.ok(
                adminService.getRides(status, userId, page, size)
        );
    }

    @GetMapping("/rides/{rideId}")
    public ResponseEntity<RideDto> getRide(@PathVariable long rideId) {

        return ResponseEntity.ok(adminService.getRide(rideId));
    }
}
