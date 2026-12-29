package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.dto.RideDto;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.dto.RiderRideDto;
import com.saurabh.ridebooking.entities.Ride;
import com.saurabh.ridebooking.entities.RideRequest;
import com.saurabh.ridebooking.entities.enums.RideStatus;
import com.saurabh.ridebooking.utils.GeometryUtils;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;

/** Turns rides and requests into what a rider or a driver may see of them. */
@Component
public class RideMapper {

    private final ModelMapper modelMapper;

    public RideMapper(ModelMapper modelMapper) {
        this.modelMapper = modelMapper;
    }

    public RideRequestDto toRideRequestDto(RideRequest rideRequest) {

        RideRequestDto dto = modelMapper.map(rideRequest, RideRequestDto.class);

        dto.setPickupLocation(
                GeometryUtils.toLocationDto(rideRequest.getPickupLocation())
        );
        dto.setDropLocation(
                GeometryUtils.toLocationDto(rideRequest.getDropOffLocation())
        );
        dto.setRideId(null);

        return dto;
    }

    public RideDto toDriverRideDto(Ride ride) {

        return toRideDto(ride, RideDto.class);
    }

    public RiderRideDto toRiderRideDto(Ride ride) {

        RiderRideDto dto = toRideDto(ride, RiderRideDto.class);

        // The code is only useful until the driver starts the ride.
        dto.setOtp(
                ride.getRideStatus() == RideStatus.CONFIRMED
                        ? ride.getOtp()
                        : null
        );

        return dto;
    }

    private <T extends RideDto> T toRideDto(Ride ride, Class<T> type) {

        T dto = modelMapper.map(ride, type);

        dto.setPickupLocation(
                GeometryUtils.toLocationDto(ride.getPickupLocation())
        );
        dto.setDropLocation(
                GeometryUtils.toLocationDto(ride.getDropOffLocation())
        );

        return dto;
    }
}
