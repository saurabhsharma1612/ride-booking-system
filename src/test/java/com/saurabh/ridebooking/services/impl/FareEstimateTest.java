package com.saurabh.ridebooking.services.impl;

import com.saurabh.ridebooking.dto.FareEstimateRequestDto;
import com.saurabh.ridebooking.dto.LocationDto;
import com.saurabh.ridebooking.repository.RideRequestRepository;
import com.saurabh.ridebooking.repository.RiderRepository;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.services.PaymentService;
import com.saurabh.ridebooking.services.RatingService;
import com.saurabh.ridebooking.services.RideMapper;
import com.saurabh.ridebooking.services.RideService;
import com.saurabh.ridebooking.services.RideUpdatePublisher;
import com.saurabh.ridebooking.strategies.RideFareCalculationStrategySelector;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.GeometryFactory;
import org.modelmapper.ModelMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class FareEstimateTest {

    @Test
    void pricesTheRouteWithoutRequestingARide() {
        LocationDto pickup = new LocationDto(12.97, 77.59);
        LocationDto drop = new LocationDto(12.93, 77.62);
        RideRequestRepository rideRequestRepository = mock(RideRequestRepository.class);
        RideService rideService = mock(RideService.class);
        RideFareCalculationStrategySelector fareSelector =
                mock(RideFareCalculationStrategySelector.class);
        when(fareSelector.getStrategy()).thenReturn(route -> {
            assertEquals(pickup, route.getPickupLocation());
            assertEquals(drop, route.getDropLocation());
            return 141.388;
        });
        RiderServiceImpl riderService = new RiderServiceImpl(
                mock(RiderRepository.class),
                mock(UserRepository.class),
                rideRequestRepository,
                new ModelMapper(),
                fareSelector,
                new GeometryFactory(),
                rideService,
                mock(RatingService.class),
                mock(PaymentService.class),
                new RideMapper(new ModelMapper()),
                mock(RideUpdatePublisher.class)
        );

        double fare = riderService
                .estimateFare(new FareEstimateRequestDto(pickup, drop))
                .fare();

        assertEquals(141.39, fare);
        verifyNoInteractions(rideRequestRepository, rideService);
    }
}
