package com.saurabh.ridebooking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StartRideDto {

    @NotNull(message = "OTP is required")
    @Pattern(regexp = "[0-9]{6}", message = "OTP must be 6 digits")
    private String otp;
}
