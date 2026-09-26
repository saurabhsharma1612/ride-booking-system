package com.saurabh.ridebooking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DriverOnboardingDto {

    @Valid
    @NotNull(message = "Current location is required")
    private LocationDto currentLocation;
}
