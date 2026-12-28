package com.saurabh.ridebooking.exceptions;

public class IncorrectOtpException extends IllegalArgumentException {

    public IncorrectOtpException(String message) {
        super(message);
    }
}
