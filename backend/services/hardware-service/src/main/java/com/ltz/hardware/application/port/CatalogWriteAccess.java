package com.ltz.hardware.application.port;

import java.util.UUID;

/** Katalog yazma yetkisi ({@code hardware:catalog:write}) kontrolü; yetkisizse istek reddedilir. */
public interface CatalogWriteAccess {
    String PERMISSION = "hardware:catalog:write";
    UUID requireWriter();
}
