package com.ltz.event.infrastructure.persistence.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ltz.event.domain.entity.EventParticipation;
import com.ltz.event.domain.enums.ParticipationStatus;

/** Katılım deposu (EVT-08/09). Sayaç ve toplu işlemler kasıtlı olarak native, tek ifadelik, atomik UPDATE'lerdir. */
public interface EventParticipationRepository extends JpaRepository<EventParticipation, UUID> {

	/** Katılımı hem etkinlik hem kullanıcı kimliği ve istenen durumla sınırlar. */
	Optional<EventParticipation> findByEventIdAndUserIdAndStatus(UUID eventId, UUID userId, ParticipationStatus status);

	/** Sayfadaki etkinlikler için kullanıcının geçerli (ACTIVE/ATTENDED) katılımları; tek sorgu (N+1 yok). */
	List<EventParticipation> findByUserIdAndEventIdInAndStatusIn(UUID userId, Collection<UUID> eventIds,
			Collection<ParticipationStatus> statuses);

	/**
	 * Kontenjanı tek atomik UPDATE ile ayırır: etkinlik açıksa ve kontenjan varsa sayaç artar. 0 dönerse etkinlik kapalı
	 * ya da doludur. Satır kilidi UPDATE sırasında alınır, eşzamanlı istekler sırayla çalışır; CHECK kısıtı ikinci güvencedir.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update events set participant_count = participant_count + 1, version = version + 1, updated_at = :now
			where id = :eventId and status in ('PLANNED', 'ACTIVE') and ends_at > :now
			  and (capacity is null or participant_count < capacity)
			""", nativeQuery = true)
	int reserveSeat(@Param("eventId") UUID eventId, @Param("now") Instant now);

	/** Sayaç pozitifse bir yer açar ve etkinliğin sürümünü ilerletir. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update events set participant_count = participant_count - 1, version = version + 1, updated_at = :now
			where id = :eventId and participant_count > 0
			""", nativeQuery = true)
	int releaseSeat(@Param("eventId") UUID eventId, @Param("now") Instant now);

	/**
	 * Hesap silme: düzenleyicisi bu hesap olan, bitmemiş açık etkinliklerin geçerli katılımları etkinlik tarafından iptal
	 * edilir. Bitmiş etkinliklerin katılımları korunur (KD-3). Bitiş zamanına bakılır; saklanan durum bitince değişmez.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update event_participations
			set status = 'CANCELLED_BY_EVENT', cancelled_at = :now, updated_at = :now, version = version + 1
			where status = 'ACTIVE'
			  and event_id in (select id from events
			                   where organizer_id = :accountId and status in ('PLANNED', 'ACTIVE') and ends_at > :now)
			""", nativeQuery = true)
	int cancelParticipationsOfOrganizerEvents(@Param("accountId") UUID accountId, @Param("now") Instant now);

	/** Hesap silme: düzenleyicisi bu hesap olan, bitmemiş açık etkinlikleri iptal eder ve sayaçlarını sıfırlar. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update events set status = 'CANCELLED', participant_count = 0, version = version + 1, updated_at = :now
			where organizer_id = :accountId and status in ('PLANNED', 'ACTIVE') and ends_at > :now
			""", nativeQuery = true)
	int cancelOpenEventsOfOrganizer(@Param("accountId") UUID accountId, @Param("now") Instant now);

	/**
	 * Hesap silme (KD-3, KD-3a): hesabın tüm etkinliklerinde kullanıcının yazdığı başlık ve açıklama sabit metne döner,
	 * düzenleyici bağlantısı kaldırılır. Auth silme rehberine göre onay, kişisel veri kalmadığı anlamına gelir. Tarihler,
	 * durum, oyun, platformlar ve başkalarının katılımları korunur.
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update events set organizer_id = null, title = 'Silinmiş etkinlik',
			  description = 'Bu etkinliğin düzenleyicisi hesabını sildi.', version = version + 1, updated_at = :now
			where organizer_id = :accountId
			""", nativeQuery = true)
	int detachOrganizer(@Param("accountId") UUID accountId, @Param("now") Instant now);

	/** Katılımcı listesine erişim denetimi için ilgili durumdaki kaydın varlığını sınar. */
	boolean existsByEventIdAndUserIdAndStatus(UUID eventId, UUID userId, ParticipationStatus status);

	/** EVT-12: etkinliğin geçerli katılımları, katılma sırasıyla. */
	Page<EventParticipation> findByEventIdAndStatusInOrderByJoinedAtAscIdAsc(UUID eventId,
			Collection<ParticipationStatus> statuses, Pageable pageable);

	/**
	 * EVT-23: kullanıcının katılım kayıtları, etkinlik başlangıcına göre yeniden eskiye. {@code state}: {@code ALL},
	 * {@code UPCOMING} (PLANNED ve henüz başlamamış), {@code COMPLETED} (iptal edilmemiş; COMPLETED ya da bitiş zamanı
	 * gelmiş), {@code CANCELLED} (etkinliğin kendisi iptal). Süren etkinlik yalnız {@code ALL}'da görünür. Koşullar
	 * {@code Event#statusAt} ile aynıdır: otomatik durum geçişleri (EVT-16) olmadığından durum zamana göre türetilir.
	 */
	@Query(value = """
			select p from EventParticipation p join Event e on e.id = p.eventId
			where p.userId = :userId
			  and (:state = 'ALL'
			    or (:state = 'CANCELLED' and e.status = com.ltz.event.domain.enums.EventStatus.CANCELLED)
			    or (:state = 'UPCOMING' and e.status = com.ltz.event.domain.enums.EventStatus.PLANNED and e.startsAt > :now)
			    or (:state = 'COMPLETED' and e.status <> com.ltz.event.domain.enums.EventStatus.CANCELLED
			      and (e.status = com.ltz.event.domain.enums.EventStatus.COMPLETED or e.endsAt <= :now)))
			order by e.startsAt desc, p.joinedAt desc, p.id desc
			""", countQuery = """
			select count(p) from EventParticipation p join Event e on e.id = p.eventId
			where p.userId = :userId
			  and (:state = 'ALL'
			    or (:state = 'CANCELLED' and e.status = com.ltz.event.domain.enums.EventStatus.CANCELLED)
			    or (:state = 'UPCOMING' and e.status = com.ltz.event.domain.enums.EventStatus.PLANNED and e.startsAt > :now)
			    or (:state = 'COMPLETED' and e.status <> com.ltz.event.domain.enums.EventStatus.CANCELLED
			      and (e.status = com.ltz.event.domain.enums.EventStatus.COMPLETED or e.endsAt <= :now)))
			""")
	Page<EventParticipation> history(@Param("userId") UUID userId, @Param("state") String state,
			@Param("now") Instant now, Pageable pageable);

	/** Hesap silme: kullanıcının geçerli katılımlarının tuttuğu kontenjan geri verilir (silmeden ÖNCE çağrılır). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = """
			update events set participant_count = participant_count - 1, version = version + 1, updated_at = :now
			where participant_count > 0
			  and id in (select event_id from event_participations where user_id = :accountId and status in ('ACTIVE', 'ATTENDED'))
			""", nativeQuery = true)
	int releaseSeatsOfUser(@Param("accountId") UUID accountId, @Param("now") Instant now);

	/** Hesap silinirken yerler serbest bırakıldıktan sonra kullanıcının katılımlarını temizler. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "delete from event_participations where user_id = :accountId", nativeQuery = true)
	int deleteByUser(@Param("accountId") UUID accountId);
}
