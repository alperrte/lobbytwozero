package com.ltz.hardware.application.port;

public interface DealImageModeration {
    void check(String mimeType, byte[] content);
}
