package com.saurabh.ridebooking.strategies;

import com.saurabh.ridebooking.configs.RideStrategyConfig;
import com.saurabh.ridebooking.strategies.impl.RideFareDefaultFareCalculationStrategy;
import com.saurabh.ridebooking.strategies.impl.RideFareSurgePricingFareCalculationStrategy;
import org.springframework.stereotype.Service;

@Service
public class RideFareCalculationStrategySelector {

    private final RideStrategyConfig strategyConfig;
    private final RideFareDefaultFareCalculationStrategy defaultFareStrategy;
    private final RideFareSurgePricingFareCalculationStrategy surgeFareStrategy;

    public RideFareCalculationStrategySelector(
            RideStrategyConfig strategyConfig,
            RideFareDefaultFareCalculationStrategy defaultFareStrategy,
            RideFareSurgePricingFareCalculationStrategy surgeFareStrategy
    ) {
        this.strategyConfig = strategyConfig;
        this.defaultFareStrategy = defaultFareStrategy;
        this.surgeFareStrategy = surgeFareStrategy;
    }

    public RideFareCalculationStrategy getStrategy() {
        return switch (
                strategyConfig.getPricingStrategy().toLowerCase()
                ) {
            case "default" -> defaultFareStrategy;
            case "surge" -> surgeFareStrategy;

            default -> throw new IllegalArgumentException(
                    "Unsupported pricing strategy: "
                            + strategyConfig.getPricingStrategy()
            );
        };
    }
}
