package com.saurabh.ridebooking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class FareEstimateRequestDto {

    @Valid
    @NotNull(message = "Pickup location is required")
    private LocationDto pickupLocation;

    @Valid
    @NotNull(message = "Drop location is required")
    private LocationDto dropLocation;
}
