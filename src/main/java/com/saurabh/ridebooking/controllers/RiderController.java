package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.dto.DriverDto;
import com.saurabh.ridebooking.dto.FareEstimateDto;
import com.saurabh.ridebooking.dto.FareEstimateRequestDto;
import com.saurabh.ridebooking.dto.PageResponseDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.dto.RiderDto;
import com.saurabh.ridebooking.dto.RiderRideDto;
import com.saurabh.ridebooking.services.RiderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;

@RestController
@RequestMapping("/rider")
@Validated
public class RiderController {

    private final RiderService riderService;

    public RiderController(RiderService riderService) {
        this.riderService = riderService;
    }

    @PostMapping("/ride/estimate")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<FareEstimateDto> estimateFare(
            @RequestBody @Valid FareEstimateRequestDto fareEstimateRequestDto
    ) {

        return ResponseEntity.ok(
                riderService.estimateFare(fareEstimateRequestDto)
        );
    }

    @PostMapping("/ride/request")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<RideRequestDto> requestRide(
            @RequestBody @Valid RideRequestDto rideRequestDto
    ) {

        RideRequestDto response =
                riderService.requestRide(rideRequestDto);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/ride/request/{rideRequestId}")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<RideRequestDto> getMyRideRequest(
            @PathVariable Long rideRequestId
    ) {

        return ResponseEntity.ok(
                riderService.getMyRideRequest(rideRequestId)
        );
    }

    @PutMapping("/ride/request/{rideRequestId}/cancel")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<RideRequestDto> cancelRideRequest(
            @PathVariable Long rideRequestId
    ) {

        return ResponseEntity.ok(
                riderService.cancelRideRequest(rideRequestId)
        );
    }

    @GetMapping("/profile")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<RiderDto> getMyProfile() {

        return ResponseEntity.ok(
                riderService.getMyProfile()
        );
    }

    @GetMapping("/rides")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<PageResponseDto<RiderRideDto>> getAllMyRides(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "Page must be zero or greater") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "Size must be at least 1")
            @Max(value = 100, message = "Size must not exceed 100") int size
    ) {

        return ResponseEntity.ok(
                riderService.getAllMyRides(page, size)
        );
    }

    @PutMapping("/rides/{rideId}/cancel")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<RiderRideDto> cancelRide(
            @PathVariable Long rideId
    ) {

        RiderRideDto response =
                riderService.cancelRide(rideId);

        return ResponseEntity.ok(response);
    }

    @PutMapping("/rides/{rideId}/rate-driver")
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<DriverDto> rateDriver(
            @PathVariable Long rideId,
            @RequestParam Integer rating
    ) {

        return ResponseEntity.ok(
                riderService.rateDriver(
                        rideId,
                        rating
                )
        );
    }
}
