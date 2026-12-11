package com.ltz.event.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.event.api.dto.request.PageQuery;
import com.ltz.event.api.dto.response.EventSummaryResponse;
import com.ltz.event.api.dto.response.MyParticipationPageResponse;
import com.ltz.event.api.dto.response.MyParticipationResponse;
import com.ltz.event.api.dto.response.ParticipantPageResponse;
import com.ltz.event.api.dto.response.ParticipantResponse;
import com.ltz.event.application.port.CurrentUserPort;
import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.entity.EventParticipation;
import com.ltz.event.domain.enums.HistoryState;
import com.ltz.event.domain.enums.ParticipationStatus;
import com.ltz.event.domain.exception.EventActionForbiddenException;
import com.ltz.event.infrastructure.persistence.repository.EventParticipationRepository;
import com.ltz.event.infrastructure.persistence.repository.EventRepository;

/** Katılımcı listesi (EVT-12) ve kullanıcının kendi kayıt geçmişi (EVT-23). Yalnız okur. */
@Service
@Transactional(readOnly = true)
public class ParticipationQueryService {

	private final EventParticipationRepository participationRepository;
	private final EventRepository eventRepository;
	private final EventAccess eventAccess;
	private final EventService eventService;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ParticipationQueryService(EventParticipationRepository participationRepository, EventRepository eventRepository,
			EventAccess eventAccess, EventService eventService, CurrentUserPort currentUser, Clock clock) {
		this.participationRepository = participationRepository;
		this.eventRepository = eventRepository;
		this.eventAccess = eventAccess;
		this.eventService = eventService;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * Listeyi organizatör, etkinliğin geçerli kaydı olanlar, MODERATOR ve ADMIN görür; diğerleri 403 alır (sayı
	 * etkinlik yanıtında herkese görünür). Yalnız hesap kimliği ve kayıt zamanı döner.
	 */
	public ParticipantPageResponse participants(UUID eventId, PageQuery query) {
		UUID viewerId = currentUser.requireUserId();
		Event event = eventAccess.require(eventId);
		boolean allowed = Objects.equals(event.getOrganizerId(), viewerId) || currentUser.isModeratorOrAdmin()
				|| participationRepository.existsByEventIdAndUserIdAndStatus(eventId, viewerId, ParticipationStatus.ACTIVE);
		if (!allowed) {
			throw EventActionForbiddenException.participantListHidden();
		}
		Page<EventParticipation> page = participationRepository.findByEventIdAndStatusInOrderByJoinedAtAscIdAsc(eventId,
				EventService.CURRENT_PARTICIPATIONS, PageRequest.of(query.pageOrDefault(), query.sizeOrDefault()));
		List<ParticipantResponse> items = page.getContent().stream()
				.map(participation -> new ParticipantResponse(participation.getUserId(), participation.getJoinedAt()))
				.toList();
		return new ParticipantPageResponse(items, page.getNumber(), page.getSize(), page.getTotalElements(),
				page.getTotalPages(), page.hasNext());
	}

	/** Yalnız isteği yapanın kendi kayıtları. Kayıt, doğrulanmış fiilî katılım değildir. */
	public MyParticipationPageResponse myParticipations(HistoryState state, PageQuery query) {
		UUID viewerId = currentUser.requireUserId();
		Instant now = Instant.now(clock);
		Page<EventParticipation> page = participationRepository.history(viewerId,
				(state == null ? HistoryState.ALL : state).name(), now,
				PageRequest.of(query.pageOrDefault(), query.sizeOrDefault()));
		List<Event> events = eventRepository.findAllById(
				page.getContent().stream().map(EventParticipation::getEventId).collect(Collectors.toSet()));
		Function<Event, EventSummaryResponse> summary = eventService.summaries(events, viewerId, now);
		Map<UUID, Event> byId = events.stream().collect(Collectors.toMap(Event::getId, Function.identity()));
		List<MyParticipationResponse> items = page.getContent().stream()
				.map(participation -> new MyParticipationResponse(participation.getId(), participation.getStatus(),
						participation.getJoinedAt(), participation.getCancelledAt(),
						summary.apply(byId.get(participation.getEventId()))))
				.toList();
		return new MyParticipationPageResponse(items, page.getNumber(), page.getSize(), page.getTotalElements(),
				page.getTotalPages(), page.hasNext());
	}
}
