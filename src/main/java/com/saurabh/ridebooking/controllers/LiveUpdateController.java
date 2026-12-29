package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.exceptions.ResourceNotFoundException;
import com.saurabh.ridebooking.repository.UserRepository;
import com.saurabh.ridebooking.services.LiveUpdate.Audience;
import com.saurabh.ridebooking.services.LiveUpdate.Channel;
import com.saurabh.ridebooking.services.LiveUpdateConnections;
import com.saurabh.ridebooking.services.RideStateService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.security.Principal;

@RestController
public class LiveUpdateController {

    private final LiveUpdateConnections connections;
    private final RideStateService rideStateService;
    private final UserRepository userRepository;

    public LiveUpdateController(
            LiveUpdateConnections connections,
            RideStateService rideStateService,
            UserRepository userRepository
    ) {
        this.connections = connections;
        this.rideStateService = rideStateService;
        this.userRepository = userRepository;
    }

    @GetMapping(value = "/rider/updates", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasRole('USER')")
    public SseEmitter getRiderUpdates(Principal principal) {

        long userId = getUserId(principal);

        return connections.open(
                new Channel(Audience.RIDER, userId),
                () -> rideStateService.getRiderState(userId)
        );
    }

    @GetMapping(value = "/driver/updates", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasRole('DRIVER')")
    public SseEmitter getDriverUpdates(Principal principal) {

        long userId = getUserId(principal);

        return connections.open(
                new Channel(Audience.DRIVER, userId),
                () -> rideStateService.getDriverState(userId)
        );
    }

    private long getUserId(Principal principal) {

        return userRepository.findByEmail(principal.getName())
                .map(User::getId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found")
                );
    }
}
