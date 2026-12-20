package com.ltz.user.application.service;

import com.ltz.user.application.port.MediaStoragePort;
import com.ltz.user.domain.entity.UserMedia;

/** Bir görsel satırına ait tüm dosyaları (büyük ve varsa küçük sürüm) siler. Dosya yoksa hata vermez. */
final class MediaFiles {

    /** Yalnız statik yardımcı içerir; nesnesi oluşturulmaz. */
    private MediaFiles() {
    }

    /** Satırın büyük ve varsa küçük dosyasını depodan siler. */
    static void delete(MediaStoragePort storage, UserMedia row) {
        storage.delete(row.largeFileName());
        if (row.smallFileName() != null) {
            storage.delete(row.smallFileName());
        }
    }
}
