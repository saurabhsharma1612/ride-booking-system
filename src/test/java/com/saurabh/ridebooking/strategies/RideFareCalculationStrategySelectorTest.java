package com.saurabh.ridebooking.strategies;

import com.saurabh.ridebooking.configs.RideStrategyConfig;
import com.saurabh.ridebooking.strategies.impl.RideFareDefaultFareCalculationStrategy;
import com.saurabh.ridebooking.strategies.impl.RideFareSurgePricingFareCalculationStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class RideFareCalculationStrategySelectorTest {

    private RideStrategyConfig strategyConfig;
    private RideFareDefaultFareCalculationStrategy defaultFareStrategy;
    private RideFareSurgePricingFareCalculationStrategy surgeFareStrategy;
    private RideFareCalculationStrategySelector selector;

    @BeforeEach
    void setUp() {
        strategyConfig = new RideStrategyConfig();

        defaultFareStrategy =
                mock(RideFareDefaultFareCalculationStrategy.class);

        surgeFareStrategy =
                mock(RideFareSurgePricingFareCalculationStrategy.class);

        selector = new RideFareCalculationStrategySelector(
                strategyConfig,
                defaultFareStrategy,
                surgeFareStrategy
        );
    }

    @Test
    void selectsDefaultFareStrategyByDefault() {
        assertEquals(
                defaultFareStrategy,
                selector.getStrategy()
        );
    }

    @Test
    void selectsSurgeFareStrategy() {
        strategyConfig.setPricingStrategy("surge");

        assertEquals(
                surgeFareStrategy,
                selector.getStrategy()
        );
    }

    @Test
    void rejectsUnsupportedPricingStrategy() {
        strategyConfig.setPricingStrategy("unsupported");

        assertThrows(
                IllegalArgumentException.class,
                () -> selector.getStrategy()
        );
    }
}
