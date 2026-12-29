package com.saurabh.ridebooking.exceptions;

public class LoginExpiredException extends RuntimeException {

    public LoginExpiredException() {
        super("Your login has expired. Log in again.");
    }
}
