package com.ltz.mail.infrastructure.persistence.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Silinen hesapların izi ({@code erased_accounts}). Yöntemler çağıranın işlemi içinde çalışır. */
@Repository
@RequiredArgsConstructor
public class ErasedAccountRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /** Hesap başına işlem sonuna kadar süren kilit: silme ile eşzamanlı kuyruğa alma sıraya girer. */
    public void lock(UUID userId) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(:id, 0))", Map.of("id", userId.toString()),
                resultSet -> null);
    }

    /** Hesabın verisi daha önce silinmiş mi. */
    public boolean isErased(UUID userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM erased_accounts WHERE user_id = :id)", Map.of("id", userId),
                Boolean.class));
    }

    /** Hesabı silinmiş olarak kaydeder; zaten kayıtlıysa bir şey yapmaz. */
    public void markErased(UUID userId, Instant now) {
        jdbc.update("INSERT INTO erased_accounts (user_id, erased_at) VALUES (:id, :now) ON CONFLICT (user_id) DO NOTHING",
                Map.of("id", userId, "now", Timestamp.from(now)));
    }
}
