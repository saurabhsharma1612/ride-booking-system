package com.saurabh.ridebooking.services;

/** One message for everyone connected to the channel. */
public record LiveUpdate(
        Channel channel,
        String name,
        Object data
) {

    public enum Audience { RIDER, DRIVER }

    /**
     * A user can be both a rider and a driver. The two are kept apart because a
     * rider sees things a driver must not, such as the OTP.
     */
    public record Channel(Audience audience, long userId) {
    }
}
