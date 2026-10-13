
package com.saurabh.ridebooking.configs;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ride")
public class RideStrategyConfig {

    private String matchingStrategy = "nearest";
    private String pricingStrategy = "default";
    private double surgeMultiplier = 1.5;

    public String getMatchingStrategy() {
        return matchingStrategy;
    }

    public void setMatchingStrategy(String matchingStrategy) {
        this.matchingStrategy = matchingStrategy;
    }

    public String getPricingStrategy() {
        return pricingStrategy;
    }

    public void setPricingStrategy(String pricingStrategy) {
        this.pricingStrategy = pricingStrategy;
    }

    public double getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public void setSurgeMultiplier(double surgeMultiplier) {
        if (!Double.isFinite(surgeMultiplier) || surgeMultiplier <= 0) {
            throw new IllegalArgumentException(
                    "Surge multiplier must be a finite number greater than zero"
            );
        }

        this.surgeMultiplier = surgeMultiplier;
    }
}
