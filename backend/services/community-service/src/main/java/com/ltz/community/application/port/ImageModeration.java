package com.ltz.community.application.port;

public interface ImageModeration {
    void check(String mimeType, byte[] content);
}
