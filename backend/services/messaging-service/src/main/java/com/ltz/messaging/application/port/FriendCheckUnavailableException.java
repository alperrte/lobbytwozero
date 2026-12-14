package com.ltz.messaging.application.port;

public class FriendCheckUnavailableException extends RuntimeException {

    public FriendCheckUnavailableException(String message) {
        super(message);
    }

    public FriendCheckUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
