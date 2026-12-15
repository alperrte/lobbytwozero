package com.ltz.messaging.application.port;

/** Arkadaşlık sorgusu social-service'ten yanıtlanamadı. */
public class FriendCheckUnavailableException extends RuntimeException {

    public FriendCheckUnavailableException(String message) {
        super(message);
    }

    public FriendCheckUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
