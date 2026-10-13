
package com.saurabh.ridebooking.strategies.impl;

import com.saurabh.ridebooking.configs.RideStrategyConfig;
import com.saurabh.ridebooking.dto.RideRequestDto;
import com.saurabh.ridebooking.strategies.RideFareCalculationStrategy;
import org.springframework.stereotype.Service;

@Service
public class RideFareSurgePricingFareCalculationStrategy
        implements RideFareCalculationStrategy {

    private final RideFareDefaultFareCalculationStrategy defaultFareStrategy;
    private final RideStrategyConfig strategyConfig;

    public RideFareSurgePricingFareCalculationStrategy(
            RideFareDefaultFareCalculationStrategy defaultFareStrategy,
            RideStrategyConfig strategyConfig
    ) {
        this.defaultFareStrategy = defaultFareStrategy;
        this.strategyConfig = strategyConfig;
    }

    @Override
    public double calculateFare(RideRequestDto rideRequestDto) {
        return defaultFareStrategy.calculateFare(rideRequestDto)
                * strategyConfig.getSurgeMultiplier();
    }
}
