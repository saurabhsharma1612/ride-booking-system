package com.saurabh.ridebooking.dto;

/** Tells a driver that a request is no longer offered to them, but not why. */
public record OfferWithdrawnDto(Long rideRequestId) {
}
