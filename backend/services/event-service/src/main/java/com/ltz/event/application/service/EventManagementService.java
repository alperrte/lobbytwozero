package com.ltz.event.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.ltz.event.api.dto.request.UpdateEventRequest;
import com.ltz.event.api.dto.response.EventResponse;
import com.ltz.event.application.mapper.EventMapper;
import com.ltz.event.application.port.CurrentUserPort;
import com.ltz.event.application.port.GameCatalogPort;
import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.enums.EventPlatform;
import com.ltz.event.domain.enums.EventStatus;
import com.ltz.event.domain.exception.EventStateConflictException;
import com.ltz.event.domain.exception.GameNotAvailableException;
import com.ltz.event.infrastructure.persistence.repository.EventRepository;

/**
 * Organizatörün kendi etkinliğini yönetmesi: güncelleme (EVT-14) ve iptal (EVT-15). Mevcut oluşturma, katılma ve
 * listeleme akışlarını değiştirmez. Katılımcılara giden iptal/güncelleme bildirimleri aynı transaction'da outbox'a
 * yazılır ({@link EventNotifications}). Yönetici/moderatör müdahalesi ortak Admin aşamasındadır.
 */
@Service
public class EventManagementService {

	private final EventRepository eventRepository;
	private final EventAccess eventAccess;
	private final EventMapper eventMapper;
	private final CurrentUserPort currentUser;
	private final GameCatalogPort gameCatalog;
	private final TransactionOperations transactions;
	private final Clock clock;
	private final GameIdentityGuard gameIdentityGuard;
	private final EventNotifications notifications;

	public EventManagementService(EventRepository eventRepository, EventAccess eventAccess, EventMapper eventMapper,
			CurrentUserPort currentUser, GameCatalogPort gameCatalog, TransactionOperations transactions, Clock clock,
			GameIdentityGuard gameIdentityGuard, EventNotifications notifications) {
		this.eventRepository = eventRepository;
		this.eventAccess = eventAccess;
		this.eventMapper = eventMapper;
		this.currentUser = currentUser;
		this.gameCatalog = gameCatalog;
		this.transactions = transactions;
		this.clock = clock;
		this.gameIdentityGuard = gameIdentityGuard;
		this.notifications = notifications;
	}

	/**
	 * Yalnız başlamadan önce. Oyun bağlantısı değişiyorsa oluşturmadaki sözleşmeyle doğrulanır; bu dış çağrı
	 * transaction dışındadır. Yanıttaki izleyici alanları organizatöre aittir (katılım yok, katılamaz).
	 * Yeni bir oyuna bağlanıyorsa GAME-26 yazma engeli, oluşturmadaki gibi ({@link EventWriter}) kayıtla aynı transaction'da
	 * denetlenir; oyun değişmiyor ya da kaldırılıyorsa yeni ilişki yazılmadığından engel yoktur.
	 */
	public EventResponse updateEvent(UUID eventId, UpdateEventRequest request) {
		UUID userId = currentUser.requireUserId();
		Event current = eventAccess.requireOwned(eventId, userId);
		requireNotStarted(current, Instant.now(clock));
		if (request.gameId() != null && !Objects.equals(request.gameId(), current.getGameId())
				&& !gameCatalog.isAvailable(request.gameId())) {
			throw new GameNotAvailableException();
		}
		return transactions.execute(status -> {
			Event event = eventAccess.lockOwned(eventId, userId);
			Instant now = Instant.now(clock);
			requireNotStarted(event, now);
			UUID previousGameId = event.getGameId();
			EventChanges before = EventChanges.of(event);
			event.revise(new Event.Options(request.gameId(), platformsOf(request.platforms()), request.capacity()),
					request.title().strip(), request.description().strip(),
					new Event.Period(request.startsAt(), request.endsAt()), now);
			if (event.getGameId() != null && !Objects.equals(event.getGameId(), previousGameId)) {
				gameIdentityGuard.requireWritable(event.getGameId());
			}
			Event saved = eventRepository.saveAndFlush(event);
			// NOT-EVT-03: yalnız gerçek değişiklikte, aynı transaction'da (geri alınırsa bildirim de yok).
			notifications.eventUpdated(saved, before.changedTo(EventChanges.of(saved)), userId, now);
			return eventMapper.toResponse(saved);
		});
	}

	/**
	 * Bitmemiş etkinliği iptal eder; geçerli katılımlar {@code CANCELLED_BY_EVENT} olur ve sayaç sıfırlanır (hesap
	 * silmenin ürettiği durumun aynısı). Tekrar istek zararsızdır.
	 */
	public EventResponse cancelEvent(UUID eventId) {
		UUID userId = currentUser.requireUserId();
		return transactions.execute(status -> {
			Event event = eventAccess.lockOwned(eventId, userId);
			Instant now = Instant.now(clock);
			EventStatus state = event.statusAt(now);
			if (state == EventStatus.COMPLETED) {
				throw new EventStateConflictException(EventStateConflictException.Reason.EVENT_ENDED);
			}
			if (state != EventStatus.CANCELLED) {
				// NOT-EVT-02: alıcılar toplu iptalden ÖNCE, satır kilitliyken belirlenir; tekrar iptal bildirim üretmez.
				notifications.eventCancelled(event, userId, now);
				eventRepository.cancelParticipationsOfEvent(eventId, now);
				eventRepository.markCancelled(eventId, now);
			}
			return eventMapper.toResponse(eventAccess.require(eventId));
		});
	}

	private static Set<EventPlatform> platformsOf(List<EventPlatform> platforms) {
		return platforms == null ? Set.of()
				: platforms.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
	}

	private static void requireNotStarted(Event event, Instant now) {
		EventStateConflictException.Reason reason = switch (event.statusAt(now)) {
			case PLANNED -> null;
			case ACTIVE -> EventStateConflictException.Reason.EVENT_ALREADY_STARTED;
			case COMPLETED -> EventStateConflictException.Reason.EVENT_ENDED;
			case CANCELLED -> EventStateConflictException.Reason.EVENT_CANCELLED;
		};
		if (reason != null) {
			throw new EventStateConflictException(reason);
		}
	}
}
