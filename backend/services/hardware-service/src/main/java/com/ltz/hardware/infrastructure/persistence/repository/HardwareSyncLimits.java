package com.ltz.hardware.infrastructure.persistence.repository;

import com.ltz.hardware.domain.exception.HardwareRateLimitException;
import com.ltz.hardware.domain.entity.HardwareSyncDigest;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Senkronizasyon önizleme, izin değişikliği ve uygulama için hız sınırları (dakika penceresi,
 * {@code hardware_write_limits}): önizleme kullanıcı başına 20/dk; izin verme/iptal ayrı kovada
 * kullanıcı başına 20/dk; bağlantı ucu kovası da ayrıdır, böylece aynı bağlantıdaki yoğun önizleme
 * izin iptalini engellemez. Uygulama kullanıcı başına 30/dk ve cihaz başına 10/dk; bağlantı ucu
 * (özetlenmiş) önizleme ve uygulama için ortak 120/dk, izin değişikliği için ayrı 120/dk.
 */
@Repository
public class HardwareSyncLimits {
    private static final int PREVIEW_PER_USER = 20;
    private static final int CONSENT_PER_USER = 20;
    private static final int APPLY_PER_USER = 30;
    private static final int APPLY_PER_DEVICE = 10;
    private static final int PER_PEER = 120;
    private static final int MAX_PEER_LENGTH = 128;
    /** Önizleme ve uygulama isteklerinin ortak bağlantı ucu kovası. */
    private static final String SYNC_PEER_BUCKET = "sync-peer:";
    /** İzin verme ve iptalin bağlantı ucu kovası; önizlemeyle paylaşılmaz. */
    private static final String CONSENT_PEER_BUCKET = "sync-consent-peer:";

    private final JdbcTemplate jdbc;
    public HardwareSyncLimits(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Önizleme isteği için kullanıcı ve bağlantı ucu kovalarını artırır. */
    public void preview(UUID userId, String peer) {
        acquire("sync-user:" + userId, PREVIEW_PER_USER);
        peer(SYNC_PEER_BUCKET, peer);
    }

    /** Senkronizasyon izni verme ve iptal etme; hem kullanıcı hem bağlantı ucu kovası önizlemeden bağımsızdır. */
    public void consent(UUID userId, String peer) {
        acquire("sync-consent:" + userId, CONSENT_PER_USER);
        peer(CONSENT_PEER_BUCKET, peer);
    }

    /** Uygulama isteği için kullanıcı, cihaz ve bağlantı ucu kovalarını artırır. */
    public void apply(UUID userId, UUID deviceId, String peer) {
        acquire("sync-apply-user:" + userId, APPLY_PER_USER);
        acquire("sync-device:" + userId + ":" + deviceId, APPLY_PER_DEVICE);
        peer(SYNC_PEER_BUCKET, peer);
    }

    /** Bağlantı ucunu doğrular ve verilen kovada özetleyerek sayar; ham değer saklanmaz. */
    private void peer(String bucket, String peer) {
        if (peer == null || peer.isBlank() || peer.length() > MAX_PEER_LENGTH) {
            throw new IllegalArgumentException("Geçersiz bağlantı");
        }
        acquire(bucket + HardwareSyncDigest.hash(peer), PER_PEER);
    }

    /**
     * Sayacı atomik artırır; satır dönmezse limit dolmuştur ve {@code HardwareRateLimitException}
     * fırlatılır (HardwareReviewWriteRepository.acquire ile aynı mantık).
     */
    private void acquire(String key, int limit) {
        var rows = jdbc.queryForList("""
            INSERT INTO hardware_write_limits(bucket_key,window_start,hits)
            VALUES (?,date_trunc('minute',now()),1)
            ON CONFLICT (bucket_key,window_start) DO UPDATE SET hits=hardware_write_limits.hits+1
            WHERE hardware_write_limits.hits < ? RETURNING hits
            """, Integer.class, key, limit);
        if (rows.isEmpty()) throw new HardwareRateLimitException();
    }
}
