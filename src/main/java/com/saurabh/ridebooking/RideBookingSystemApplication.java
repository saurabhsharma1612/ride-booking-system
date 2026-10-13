package com.saurabh.ridebooking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import com.saurabh.ridebooking.configs.RideStrategyConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@EnableConfigurationProperties(RideStrategyConfig.class)
@SpringBootApplication
public class RideBookingSystemApplication {

	public static void main(String[] args) {
		SpringApplication.run(RideBookingSystemApplication.class, args);
	}

}
