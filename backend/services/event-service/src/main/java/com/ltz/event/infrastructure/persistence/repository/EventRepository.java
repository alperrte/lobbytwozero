package com.ltz.event.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.enums.EventStatus;

/**
 * Etkinlik deposu. Liste, arama ve filtre sorgusu {@link EventSearchRepository#search} ile tek yerde tanımlıdır
 * (EVT-04, EVT-05, EVT-06). Satır kilitleri ve toplu güncellemeler kasıtlı olarak native, tek ifadelik SQL'dir.
 *
 * <p>Kilit sırası bütün akışlarda aynıdır: önce etkinlik satırı, sonra katılım ya da oy satırları.
 */
public interface EventRepository extends JpaRepository<Event, UUID>, EventSearchRepository {

	/** Listelenen kapsamda oyuna bağlı en az bir etkinlik var mı (yoksa oyun adı araması sonucu değiştiremez). */
	boolean existsByEndsAtAfterAndStatusInAndGameIdIsNotNull(Instant now, Collection<EventStatus> statuses);

	/**
	 * Güncelleme ve iptal için satırı transaction sonuna kadar kilitler; sürmekte olan katılımlar önce tamamlanır.
	 * Varlık bu çağrıdan <b>sonra</b> yüklenmelidir.
	 */
	@Query(value = "select id from events where id = :eventId for update", nativeQuery = true)
	Optional<UUID> lockForUpdate(@Param("eventId") UUID eventId);

	/** Okuma kilidi (oy): eşzamanlı güncelleme ve iptal bekler, aynı kilidi alan diğer işlemler beklemez. */
	@Query(value = "select id from events where id = :eventId for share", nativeQuery = true)
	Optional<UUID> lockForShare(@Param("eventId") UUID eventId);

	/**
	 * Ayrılma için, sayaç güncellemesinin zaten alacağı kilidi katılım satırından <b>önce</b> alır. Böylece hesap silme
	 * ve iptal ile kilit sırası aynı olur (karşılıklı kilitlenme olmaz).
	 */
	@Query(value = "select id from events where id = :eventId for no key update", nativeQuery = true)
	Optional<UUID> lockForSeatChange(@Param("eventId") UUID eventId);

	/** EVT-15: iptal edilen etkinliğin geçerli katılımları etkinlik tarafından iptal edilir. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update event_participations
			set status = 'CANCELLED_BY_EVENT', cancelled_at = :now, updated_at = :now, version = version + 1
			where status = 'ACTIVE' and event_id = :eventId
			""", nativeQuery = true)
	int cancelParticipationsOfEvent(@Param("eventId") UUID eventId, @Param("now") Instant now);

	/** EVT-15: etkinliği iptal eder ve sayacını sıfırlar; katılımlar aynı transaction'da önceden iptal edilmelidir. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update events set status = 'CANCELLED', participant_count = 0, version = version + 1, updated_at = :now
			where id = :eventId and status in ('PLANNED', 'ACTIVE')
			""", nativeQuery = true)
	int markCancelled(@Param("eventId") UUID eventId, @Param("now") Instant now);

	/**
	 * Hesap silme: düzenleyicinin tüm etkinlik satırlarını kimlik sırasıyla kilitler. Sürmekte olan katılımlar önce
	 * tamamlanır ve ardından gelen iptale dahil olur; sonrakiler iptal edilmiş etkinliği görür.
	 */
	@Query(value = "select id from events where organizer_id = :accountId order by id for update", nativeQuery = true)
	List<UUID> lockOrganizerEvents(@Param("accountId") UUID accountId);

	/** Hesap silme: düzenleyicinin oylama soruları sabit metne döner (düzenleyici bağlantısı kaldırılmadan önce). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update event_polls set question = 'Silinmiş oylama', updated_at = :now, version = version + 1
			where event_id in (select id from events where organizer_id = :accountId)
			""", nativeQuery = true)
	int anonymizePollQuestionsOfOrganizer(@Param("accountId") UUID accountId, @Param("now") Instant now);

	/** Hesap silme: seçenek metinleri sıra numaralı sabit metne döner. Başkalarının oyları korunur. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update event_poll_options set label = 'Seçenek ' || (position + 1)
			where poll_id in (select p.id from event_polls p join events e on e.id = p.event_id
			                  where e.organizer_id = :accountId)
			""", nativeQuery = true)
	int anonymizePollOptionsOfOrganizer(@Param("accountId") UUID accountId);

	/** Hesap silme: kullanıcının kendi oyları silinir. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "delete from event_poll_votes where user_id = :accountId", nativeQuery = true)
	int deletePollVotesOfUser(@Param("accountId") UUID accountId);
}
