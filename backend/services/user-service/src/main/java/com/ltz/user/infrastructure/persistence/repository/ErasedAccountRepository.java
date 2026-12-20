package com.ltz.user.infrastructure.persistence.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Silinen hesapların izi ({@code erased_accounts}). Her çağrı bir transaction içinde yapılmalıdır. */
@Repository
@RequiredArgsConstructor
public class ErasedAccountRepository {

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * Hesabı transaction sonuna kadar kilitler. Silme ile profil açma aynı kilidi aldığından, biri bitmeden öbürü
     * karar veremez; kilit sonrası okumalar commit edilmiş silme izini görür.
     */
    public void lock(UUID userId) {
        RowCallbackHandler ignore = row -> {
        };
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(:id, 0))",
                new MapSqlParameterSource("id", userId.toString()), ignore);
    }

    /** Hesap daha önce silinmiş mi. */
    public boolean isErased(UUID userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM erased_accounts WHERE user_id = :id)",
                new MapSqlParameterSource("id", userId), Boolean.class));
    }

    /** Silme izini yazar; iz zaten varsa değişmez. */
    public void markErased(UUID userId, Instant erasedAt) {
        jdbc.update("""
                INSERT INTO erased_accounts (user_id, erased_at) VALUES (:id, :erasedAt)
                ON CONFLICT (user_id) DO NOTHING""",
                new MapSqlParameterSource("id", userId).addValue("erasedAt", Timestamp.from(erasedAt)));
    }
}
