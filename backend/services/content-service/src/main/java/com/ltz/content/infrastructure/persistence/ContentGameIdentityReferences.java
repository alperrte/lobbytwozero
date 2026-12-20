package com.ltz.content.infrastructure.persistence;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ltz.content.application.port.GameIdentityReferences;

/**
 * Content referansı: {@code contents.game_id}. Görünürlük/durum filtresi yoktur: taslak, yayımlanmış, kaldırılmış (moderasyon),
 * arşivlenmiş ve soft-delete edilmiş içerik satırları da sayılır. Kategori, kaynak, çeviri, görsel ve denetim kayıtları oyun
 * kimliği taşımaz (içerik kimliğine bağlıdır). Outbox/inbox satırları bu servisin yazdığı iş ilişkisi değil olay kaydıdır;
 * sayılmaz.
 * Yeniden üretilebilir oyun önbelleği yoktur; commit sonrası temizlenecek veri yoktur.
 */
@Repository
public class ContentGameIdentityReferences implements GameIdentityReferences {

	private final JdbcTemplate jdbc;

	public ContentGameIdentityReferences(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Oyuna bağlı içerik sayısı; Game'in kimlik birleştirme/bölme hazırlığında "bu oyunu kullanan içerik var mı" sorusunu yanıtlar.
	 */
	@Override
	public long count(UUID gameId) {
		Long count = jdbc.queryForObject("select count(*) from contents where game_id = ?", Long.class, gameId);
		return count == null ? 0 : count;
	}

	/** Content oyun verisinden türetilmiş kalıcı önbellek tutmadığı için yapacak bir şey yoktur. */
	@Override
	public void invalidateDerivedData(UUID sourceGameId, UUID targetGameId) {
		// Türetilmiş kalıcı önbellek yok.
	}
}
