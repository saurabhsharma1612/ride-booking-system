
package com.saurabh.ridebooking.strategies;

import com.saurabh.ridebooking.configs.RideStrategyConfig;
import com.saurabh.ridebooking.strategies.impl.DriverMatchingHighestRatedDriverStrategy;
import com.saurabh.ridebooking.strategies.impl.DriverMatchingNearestDriverStrategy;
import org.springframework.stereotype.Service;

@Service
public class DriverMatchingStrategySelector {

    private final RideStrategyConfig strategyConfig;
    private final DriverMatchingNearestDriverStrategy nearestDriverStrategy;
    private final DriverMatchingHighestRatedDriverStrategy highestRatedDriverStrategy;

    public DriverMatchingStrategySelector(
            RideStrategyConfig strategyConfig,
            DriverMatchingNearestDriverStrategy nearestDriverStrategy,
            DriverMatchingHighestRatedDriverStrategy highestRatedDriverStrategy
    ) {
        this.strategyConfig = strategyConfig;
        this.nearestDriverStrategy = nearestDriverStrategy;
        this.highestRatedDriverStrategy = highestRatedDriverStrategy;
    }

    public DriverMatchingStrategy getStrategy() {
        return switch (
                strategyConfig.getMatchingStrategy().toLowerCase()
                ) {
            case "nearest" -> nearestDriverStrategy;
            case "highest-rated" -> highestRatedDriverStrategy;

            default -> throw new IllegalArgumentException(
                    "Unsupported driver matching strategy: "
                            + strategyConfig.getMatchingStrategy()
            );
        };
    }
}
