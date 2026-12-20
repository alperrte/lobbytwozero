package com.ltz.content.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

import com.ltz.content.application.port.ContentFeedPort;
import com.ltz.content.domain.enums.CampaignStatus;
import com.ltz.content.domain.enums.ContentStatus;
import com.ltz.content.domain.enums.ContentType;

/**
 * Akış sorgusu parametrik SQL ile yazılır (filtreler isteğe bağlı olduğundan WHERE koşulları dinamik eklenir; hiçbir kullanıcı
 * girdisi SQL metnine birleştirilmez, hepsi bağlı parametredir). Gösterilecek çeviri, istenen dil varsa o, yoksa içeriğin ilk
 * dilidir. Arama (ILIKE benzeri "içerir"), içeriğin herhangi bir dilindeki başlık, özet ve gövdede yapılır.
 *
 * <p>İki liste vardır: herkese açık akış ({@link #find}, yalnız yayımlanmış içerik, {@code published_at} sırası) ve yönetim
 * listesi ({@link #findManaged}, silinmemiş her durum, {@code created_at} sırası). İkisi de keyset sayfalama kullanır:
 * {@code (sıralama_zamanı, id) < (imleç_zamanı, imleç_id)} satır karşılaştırması, aynı zamanlı kayıtlarda bile kayıt atlamadan
 * ve tekrarlamadan sonraki sayfayı verir; OFFSET ve COUNT yoktur. Yönetim listesinde imleçteki {@code publishedAt} alanı
 * yayınlanma değil oluşturulma zamanını taşır ({@code ManagedCriteria.after}).
 */
@Repository
public class JdbcContentFeed implements ContentFeedPort {

	/**
	 * Arama koşulu (başlık, özet ve gövdede "içerir"). LIKE kaçış karakteri ünlemdir ({@code !%}, {@code !_}, {@code !!}); ters
	 * bölü SQL ayrıştırıcılarıyla karışmasın diye seçilmedi. İfadeler V105'teki {@code pg_trgm} GIN indekslerinin ifadeleriyle
	 * birebir aynıdır ({@code lower(sütun)}); bu yüzden sorgu indeksi kullanabilir. Desen de aynı {@code lower()} ile katlanır
	 * (tek katlama kaynağı veritabanıdır). Kullanıcı metni yalnız {@code :q} bağlı parametresidir.
	 */
	static final String SEARCH_MATCH = "(lower(s.title) like lower(:q) escape '!' or lower(s.summary) like lower(:q) escape '!'"
			+ " or lower(s.body) like lower(:q) escape '!')";

	/** Gösterilecek çeviri: istenen dil varsa o, yoksa içeriğin ilk dili. */
	private static final String SHOWN_TRANSLATION = """
			join content_translations t on t.content_id = c.id and t.locale = coalesce(
			    (select r.locale from content_translations r where r.content_id = c.id and r.locale = :locale),
			    c.default_locale)
			""";

	/** Kart için okunan sütunlar: içerik alanları ve gösterilecek çevirinin dili, başlığı, özeti ({@code t} takma adı). */
	private static final String CARD_COLUMNS = "c.id, c.author_id, c.type, c.game_id, c.featured, c.published_at, "
			+ "c.event_id, c.campaign_starts_at, c.campaign_ends_at, t.locale, t.title, t.summary";

	/** Hem sorgu parametresinin hem de sonuç sütununun adı. */
	private static final String LOCALE = "locale";

	private final JdbcClient jdbc;

	public JdbcContentFeed(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Herkese açık akış: yalnız YAYIMLANMIŞ ve soft-delete edilmemiş içerik. Taslak, kaldırılmış ve silinmiş içerik hiçbir
	 * filtreyle bu listeye giremez. İsteğe bağlı filtreler (tür, oyun, öne çıkan, tarih aralığı, kategori, arama, etkinlik/kampanya)
	 * yalnız doluysa WHERE'e eklenir; hepsi bağlı parametredir. Sıra yeniden eskiye ({@code published_at desc, id desc}).
	 */
	@Override
	public List<Card> find(Criteria criteria) {
		StringBuilder sql = new StringBuilder("select " + CARD_COLUMNS + " from contents c " + SHOWN_TRANSLATION
				+ " where c.status = 'PUBLISHED' and c.deleted_at is null");
		Map<String, Object> params = new HashMap<>();
		params.put(LOCALE, criteria.locale());
		if (criteria.type() != null) {
			sql.append(" and c.type = :type");
			params.put("type", criteria.type().name());
		}
		if (criteria.gameId() != null) {
			sql.append(" and c.game_id = :gameId");
			params.put("gameId", criteria.gameId());
		}
		if (criteria.featured() != null) {
			sql.append(Boolean.TRUE.equals(criteria.featured()) ? " and c.featured" : " and not c.featured");
		}
		if (criteria.from() != null) {
			sql.append(" and c.published_at >= :from");
			params.put("from", utc(criteria.from()));
		}
		if (criteria.to() != null) {
			sql.append(" and c.published_at < :to");
			params.put("to", utc(criteria.to()));
		}
		if (!criteria.categoryCodes().isEmpty()) {
			// Çoklu kategori: seçilenlerden HERHANGİ birine sahip içerik.
			sql.append(" and exists (select 1 from content_category_assignments a")
					.append(" join content_categories k on k.id = a.category_id")
					.append(" where a.content_id = c.id and k.code in (:categories))");
			params.put("categories", criteria.categoryCodes());
		}
		if (criteria.searchPattern() != null) {
			// Birleşik arama: metin eşleşmesi YA DA aramayla bulunan oyunlardan birine bağlı içerik.
			sql.append(" and (exists (select 1 from content_translations s where s.content_id = c.id and ").append(SEARCH_MATCH)
					.append(")");
			if (!criteria.matchGameIds().isEmpty()) {
				sql.append(" or c.game_id in (:matchGameIds)");
				params.put("matchGameIds", criteria.matchGameIds());
			}
			sql.append(")");
			params.put("q", criteria.searchPattern());
		}
		appendLinkedFilters(sql, params, criteria.linked());
		// Keyset: imleçten DAHA ESKİ kayıtlar; (zaman, id) çifti eşit zamanlı kayıtlarda sırayı belirsiz bırakmaz.
		if (criteria.after() != null) {
			sql.append(" and (c.published_at, c.id) < (:afterAt, :afterId)");
			params.put("afterAt", utc(criteria.after().publishedAt()));
			params.put("afterId", criteria.after().id());
		}
		sql.append(" order by c.published_at desc, c.id desc limit :limit");
		params.put("limit", criteria.limit());

		return statement(sql, params).query(JdbcContentFeed::toCard).list();
	}

	/**
	 * Yönetim listesi (yazarın kendi içeriği ya da moderatör görünümü): soft-delete edilmemiş her durumdaki içerik; durum, tür
	 * ve yazar filtreleri isteğe bağlıdır. Sıra {@code created_at desc, id desc}; keyset koşulu da oluşturulma zamanına göredir
	 * (taslakta {@code published_at} boş olabileceği için yayınlanma zamanına göre sıralanamaz).
	 */
	@Override
	public List<ManagedCard> findManaged(ManagedCriteria criteria) {
		StringBuilder sql = new StringBuilder("select " + CARD_COLUMNS
				+ ", c.status, c.created_at, c.updated_at, c.removed_at, c.removed_reason from contents c "
				+ SHOWN_TRANSLATION + " where c.deleted_at is null");
		Map<String, Object> params = new HashMap<>();
		params.put(LOCALE, criteria.locale());
		if (criteria.authorId() != null) {
			sql.append(" and c.author_id = :authorId");
			params.put("authorId", criteria.authorId());
		}
		if (criteria.type() != null) {
			sql.append(" and c.type = :type");
			params.put("type", criteria.type().name());
		}
		if (criteria.status() != null) {
			sql.append(" and c.status = :status");
			params.put("status", criteria.status().name());
		}
		if (criteria.after() != null) {
			sql.append(" and (c.created_at, c.id) < (:afterAt, :afterId)");
			// Bu listede imleçteki "publishedAt" alanı oluşturulma zamanını taşır.
			params.put("afterAt", utc(criteria.after().publishedAt()));
			params.put("afterId", criteria.after().id());
		}
		sql.append(" order by c.created_at desc, c.id desc limit :limit");
		params.put("limit", criteria.limit());

		return statement(sql, params).query(JdbcContentFeed::toManagedCard).list();
	}

	/** Etkinlik ve kampanya filtreleri; kampanya durumu saklanmadığı için sorgu anındaki zamanla hesaplanır. */
	private static void appendLinkedFilters(StringBuilder sql, Map<String, Object> params, Linked linked) {
		if (linked.eventId() != null) {
			sql.append(" and c.event_id = :eventId");
			params.put("eventId", linked.eventId());
		}
		CampaignStatus status = linked.campaignStatus();
		if (status == null) {
			return;
		}
		sql.append(switch (status) {
			case ACTIVE -> " and c.campaign_ends_at > :now and (c.campaign_starts_at is null or c.campaign_starts_at <= :now)";
			case UPCOMING -> " and c.campaign_ends_at > :now and c.campaign_starts_at > :now";
			case EXPIRED -> " and c.campaign_ends_at <= :now";
		});
		params.put("now", utc(linked.now()));
	}

	/** Dinamik SQL'e tüm bağlı parametreleri isimleriyle ekler. */
	private StatementSpec statement(StringBuilder sql, Map<String, Object> params) {
		StatementSpec statement = jdbc.sql(sql.toString());
		for (Map.Entry<String, Object> param : params.entrySet()) {
			statement = statement.param(param.getKey(), param.getValue());
		}
		return statement;
	}

	/** Listedeki içeriklerin kategori kodları tek sorguda (N+1 yok), kategorinin {@code sort_order} sırasıyla. */
	@Override
	public Map<UUID, List<String>> categoryCodes(Collection<UUID> contentIds) {
		if (contentIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<String>> codes = new HashMap<>();
		jdbc.sql("""
				select a.content_id, k.code
				from content_category_assignments a
				join content_categories k on k.id = a.category_id
				where a.content_id in (:ids)
				order by k.sort_order
				""").param("ids", contentIds).query((rs, row) -> {
					codes.computeIfAbsent(rs.getObject("content_id", UUID.class), key -> new ArrayList<>())
							.add(rs.getString("code"));
					return row;
				}).list();
		return codes;
	}

	/**
	 * Her içeriğin kapağı: {@code sort_order} en küçük görsel. {@code distinct on (content_id)} ile içerik başına tek satır alınır;
	 * görsel baytları okunmaz, yalnız kimlik ve alternatif metinler gelir.
	 */
	@Override
	public Map<UUID, Cover> covers(Collection<UUID> contentIds) {
		if (contentIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, Cover> covers = new LinkedHashMap<>();
		jdbc.sql("""
				select distinct on (content_id) content_id, id, alt_tr, alt_en
				from content_images
				where content_id in (:ids)
				order by content_id, sort_order
				""").param("ids", contentIds).query((rs, row) -> {
					covers.put(rs.getObject("content_id", UUID.class), new Cover(rs.getObject("id", UUID.class),
							rs.getString("alt_tr"), rs.getString("alt_en")));
					return row;
				}).list();
		return covers;
	}

	private static Card toCard(ResultSet rs, int row) throws SQLException {
		return new Card(
				rs.getObject("id", UUID.class),
				rs.getObject("author_id", UUID.class),
				ContentType.valueOf(rs.getString("type")),
				rs.getString(LOCALE),
				rs.getString("title"),
				rs.getString("summary"),
				rs.getObject("game_id", UUID.class),
				rs.getBoolean("featured"),
				instant(rs, "published_at"),
				rs.getObject("event_id", UUID.class),
				instant(rs, "campaign_starts_at"),
				instant(rs, "campaign_ends_at"));
	}

	/** Yönetim kartı: akış kartı sütunlarına durum, zamanlar ve (varsa) kaldırma bilgisi eklenir. */
	private static ManagedCard toManagedCard(ResultSet rs, int row) throws SQLException {
		return new ManagedCard(toCard(rs, row), ContentStatus.valueOf(rs.getString("status")), instant(rs, "created_at"),
				instant(rs, "updated_at"), instant(rs, "removed_at"), rs.getString("removed_reason"));
	}

	/** {@code timestamptz} sütununu {@code Instant}'a çevirir; NULL ise null döner. */
	private static java.time.Instant instant(ResultSet rs, String column) throws SQLException {
		OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
		return value == null ? null : value.toInstant();
	}

	/** Sorgu parametresi için UTC zaman damgası (sütunlar {@code timestamptz}). */
	private static OffsetDateTime utc(java.time.Instant instant) {
		return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
	}
}
