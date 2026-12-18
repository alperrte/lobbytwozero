package com.ltz.hardware.domain.entity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Senkronizasyon parmak izi ve hesap/eş anahtarları için SHA-256 özeti (hex) üretir. */
public final class HardwareSyncDigest {
    private HardwareSyncDigest() { }

    /** Metnin UTF-8 baytlarının SHA-256 özetini hex olarak döner. */
    public static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 gerekli", e);
        }
    }
}
