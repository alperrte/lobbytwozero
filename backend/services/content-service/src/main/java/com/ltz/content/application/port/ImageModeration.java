package com.ltz.content.application.port;

public interface ImageModeration {
    void check(String mimeType, byte[] content);
}
