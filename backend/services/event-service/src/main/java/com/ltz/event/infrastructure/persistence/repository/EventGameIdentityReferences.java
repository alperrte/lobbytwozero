package com.ltz.event.infrastructure.persistence.repository;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ltz.event.application.port.GameIdentityReferences;

/**
 * Event referansı: {@code events.game_id}. Etkinliğin durumu (planlı, aktif, iptal, tamamlanmış) ve zamanı sayıma etki etmez:
 * oyuna bağlı her kalıcı etkinlik kaydı kullanıcı verisidir ve otomatik taşınmaz. Katılım ve platform tabloları oyun kimliği taşımaz.
 * Türetilmiş önbellek yoktur; COMMITTED kararında silinecek bir şey bulunmaz.
 */
@Repository
public class EventGameIdentityReferences implements GameIdentityReferences {

	private final JdbcTemplate jdbc;

	public EventGameIdentityReferences(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public long count(UUID gameId) {
		Long count = jdbc.queryForObject("SELECT count(*) FROM events WHERE game_id = ?", Long.class, gameId);
		return count == null ? 0 : count;
	}

	@Override
	public void invalidateDerivedData(UUID sourceGameId, UUID targetGameId) {
		// Event yeniden üretilebilir oyun önbelleği tutmaz; oyun adı bilinçli olarak kopyalanmaz (KD-5).
	}
}
