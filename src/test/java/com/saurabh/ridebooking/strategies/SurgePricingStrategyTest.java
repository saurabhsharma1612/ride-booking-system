package com.saurabh.ridebooking.strategies;

import com.saurabh.ridebooking.configs.RideStrategyConfig;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.strategies.impl.RideFareDefaultFareCalculationStrategy;
import com.saurabh.ridebooking.strategies.impl.RideFareSurgePricingFareCalculationStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SurgePricingStrategyTest {

    private RideFareDefaultFareCalculationStrategy defaultFareStrategy;
    private RideStrategyConfig strategyConfig;
    private RideFareSurgePricingFareCalculationStrategy surgeStrategy;

    @BeforeEach
    void setUp() {
        defaultFareStrategy =
                mock(RideFareDefaultFareCalculationStrategy.class);

        strategyConfig = new RideStrategyConfig();
        strategyConfig.setSurgeMultiplier(1.5);

        surgeStrategy = new RideFareSurgePricingFareCalculationStrategy(
                defaultFareStrategy,
                strategyConfig
        );
    }

    @Test
    void appliesConfiguredSurgeMultiplierToDefaultFare() {
        RideRequestDto rideRequestDto = new RideRequestDto();

        when(defaultFareStrategy.calculateFare(rideRequestDto))
                .thenReturn(100.0);

        double fare = surgeStrategy.calculateFare(rideRequestDto);

        assertEquals(150.0, fare, 0.001);
    }

    @Test
    void appliesUpdatedSurgeMultiplier() {
        RideRequestDto rideRequestDto = new RideRequestDto();
        strategyConfig.setSurgeMultiplier(2.0);

        when(defaultFareStrategy.calculateFare(rideRequestDto))
                .thenReturn(100.0);

        double fare = surgeStrategy.calculateFare(rideRequestDto);

        assertEquals(200.0, fare, 0.001);
    }

    @Test
    void rejectsZeroSurgeMultiplier() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> strategyConfig.setSurgeMultiplier(0)
        );
    }

    @Test
    void rejectsNegativeSurgeMultiplier() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> strategyConfig.setSurgeMultiplier(-1)
        );
    }

    @Test
    void rejectsNonFiniteSurgeMultiplier() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> strategyConfig.setSurgeMultiplier(Double.NaN)
        );

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> strategyConfig.setSurgeMultiplier(Double.POSITIVE_INFINITY)
        );
    }
}
