package com.saurabh.ridebooking.configs;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(LiveUpdateProperties.class)
public class LiveUpdateConfig {
}
