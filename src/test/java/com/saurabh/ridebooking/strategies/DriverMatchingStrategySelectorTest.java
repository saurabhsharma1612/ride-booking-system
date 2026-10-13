
package com.saurabh.ridebooking.strategies;

import com.saurabh.ridebooking.configs.RideStrategyConfig;
import com.saurabh.ridebooking.strategies.impl.DriverMatchingHighestRatedDriverStrategy;
import com.saurabh.ridebooking.strategies.impl.DriverMatchingNearestDriverStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class DriverMatchingStrategySelectorTest {

    private RideStrategyConfig strategyConfig;
    private DriverMatchingNearestDriverStrategy nearestDriverStrategy;
    private DriverMatchingHighestRatedDriverStrategy highestRatedDriverStrategy;
    private DriverMatchingStrategySelector selector;

    @BeforeEach
    void setUp() {
        strategyConfig = new RideStrategyConfig();

        nearestDriverStrategy =
                mock(DriverMatchingNearestDriverStrategy.class);

        highestRatedDriverStrategy =
                mock(DriverMatchingHighestRatedDriverStrategy.class);

        selector = new DriverMatchingStrategySelector(
                strategyConfig,
                nearestDriverStrategy,
                highestRatedDriverStrategy
        );
    }

    @Test
    void selectsNearestDriverStrategyByDefault() {
        assertEquals(
                nearestDriverStrategy,
                selector.getStrategy()
        );
    }

    @Test
    void selectsHighestRatedDriverStrategy() {
        strategyConfig.setMatchingStrategy("highest-rated");

        assertEquals(
                highestRatedDriverStrategy,
                selector.getStrategy()
        );
    }

    @Test
    void rejectsUnsupportedDriverMatchingStrategy() {
        strategyConfig.setMatchingStrategy("unsupported");

        assertThrows(
                IllegalArgumentException.class,
                () -> selector.getStrategy()
        );
    }
}
