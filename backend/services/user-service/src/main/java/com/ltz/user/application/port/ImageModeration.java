package com.ltz.user.application.port;

public interface ImageModeration {
    void check(String mimeType, byte[] content);
}
