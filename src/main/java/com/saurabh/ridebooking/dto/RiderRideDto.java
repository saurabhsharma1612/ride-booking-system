package com.saurabh.ridebooking.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * A ride as its rider sees it. The OTP lives here and not in RideDto so that
 * it is never sent to the driver, who has to get it from the rider.
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class RiderRideDto extends RideDto {

    /** Only set while the ride is waiting to start. */
    @ToString.Exclude
    private String otp;
}
