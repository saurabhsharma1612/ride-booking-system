package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.LocationDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.dto.RiderDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.dto.StartRideDto;
import com.saurabh.ridebooking.services.DriverService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;

import java.util.List;

@RestController
@RequestMapping("/driver")
@PreAuthorize("hasRole('DRIVER')")
@Validated
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @GetMapping("/profile")
    public ResponseEntity<DriverDto> getMyProfile() {

        return ResponseEntity.ok(
                driverService.getMyProfile()
        );
    }

    @PutMapping("/online")
    public ResponseEntity<DriverDto> goOnline() {

        return ResponseEntity.ok(driverService.goOnline());
    }

    @PutMapping("/offline")
    public ResponseEntity<DriverDto> goOffline() {

        return ResponseEntity.ok(driverService.goOffline());
    }

    @PutMapping("/location")
    public ResponseEntity<Void> updateLocation(
            @RequestBody @Valid LocationDto location
    ) {

        driverService.updateLocation(location);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/rides")
    public ResponseEntity<PageResponseDto<RideDto>> getAllMyRides(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page must be zero or greater") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "Size must be at least 1")
            @Max(value = 100, message = "Size must not exceed 100") int size
    ) {

        return ResponseEntity.ok(
                driverService.getAllMyRides(page, size)
        );
    }

    @GetMapping("/ride-requests")
    public ResponseEntity<List<RideRequestDto>> getAssignedRideRequests() {

        return ResponseEntity.ok(driverService.getAssignedRideRequests());
    }

    @PutMapping("/ride-requests/{rideRequestId}/accept")
    public ResponseEntity<RideDto> acceptRide(
            @PathVariable Long rideRequestId
    ) {

        return ResponseEntity.ok(driverService.acceptRide(rideRequestId));
    }

    @PutMapping("/ride-requests/{rideRequestId}/decline")
    public ResponseEntity<Void> declineRide(
            @PathVariable Long rideRequestId
    ) {

        driverService.declineRide(rideRequestId);

        return ResponseEntity.noContent().build();
    }

    @PutMapping("/rides/{rideId}/cancel")
    public ResponseEntity<RideDto> cancelRide(
            @PathVariable Long rideId
    ) {

        return ResponseEntity.ok(driverService.cancelRide(rideId));
    }

    @PutMapping("/rides/{rideId}/start")
    public ResponseEntity<RideDto> startRide(
            @PathVariable Long rideId,
            @RequestBody @Valid StartRideDto startRideDto
    ) {

        return ResponseEntity.ok(
                driverService.startRide(rideId, startRideDto.getOtp())
        );
    }

    @PutMapping("/rides/{rideId}/end")
    public ResponseEntity<RideDto> endRide(
            @PathVariable Long rideId
    ) {

        return ResponseEntity.ok(
                driverService.endRide(rideId)
        );
    }

    @PutMapping("/rides/{rideId}/rate-rider")
    @PreAuthorize("hasRole('DRIVER')")
    public ResponseEntity<RiderDto> rateRider(
            @PathVariable Long rideId,
            @RequestParam Integer rating
    ) {

        return ResponseEntity.ok(
                driverService.rateRider(
                        rideId,
                        rating
                )
        );
    }

}
