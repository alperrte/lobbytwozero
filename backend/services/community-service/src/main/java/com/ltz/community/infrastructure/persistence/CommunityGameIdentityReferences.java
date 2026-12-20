package com.ltz.community.infrastructure.persistence;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ltz.community.application.port.GameIdentityReferences;

/**
 * Community referansı: {@code posts.game_id} (serbest gönderi, rehber, easter egg ve oyuncu deneyimi dahil) ve
 * {@code forums.game_id}. Görünürlük/durum filtresi yoktur: HIDDEN, DELETED (soft delete) ve gizli forum kayıtları da sayılır.
 * Repost'lar oyun kimliği taşıyamaz ({@code ck_posts_repost_plain}); yorum, beğeni, rapor ve görsel kayıtları oyun kimliği
 * taşımaz. Outbox/inbox satırları bu servisin yazdığı iş ilişkisi değil giden/gelen olay kaydıdır; sayılmaz.
 * Yeniden üretilebilir oyun önbelleği yoktur; commit sonrası temizlenecek veri yoktur.
 */
@Repository
public class CommunityGameIdentityReferences implements GameIdentityReferences {

	private final JdbcTemplate jdbc;

	public CommunityGameIdentityReferences(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Oyuna bağlı toplam gönderi ve forum sayısı (durumdan bağımsız); hazırlama aşamasında "bu oyunda iş ilişkisi var mı" kararını verir. */
	@Override
	public long count(UUID gameId) {
		Long count = jdbc.queryForObject("select (select count(*) from posts where game_id = ?)"
				+ " + (select count(*) from forums where game_id = ?)", Long.class, gameId, gameId);
		return count == null ? 0 : count;
	}

	/** Community'de commit sonrası temizlenecek türetilmiş önbellek yoktur; bu yüzden hiçbir şey yapmaz. */
	@Override
	public void invalidateDerivedData(UUID sourceGameId, UUID targetGameId) {
		// Türetilmiş kalıcı önbellek yok.
	}
}
