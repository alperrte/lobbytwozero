package com.ltz.event.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.ToLongFunction;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.event.api.dto.request.PollRequest;
import com.ltz.event.api.dto.response.PollResponse;
import com.ltz.event.application.port.CurrentUserPort;
import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.entity.EventPoll;
import com.ltz.event.domain.enums.EventStatus;
import com.ltz.event.domain.enums.EventType;
import com.ltz.event.domain.exception.EventRuleViolationException;
import com.ltz.event.domain.exception.EventStateConflictException;
import com.ltz.event.domain.exception.PollNotFoundException;
import com.ltz.event.infrastructure.persistence.repository.EventPollRepository;

/**
 * Topluluk oylaması (EVT-20, karar 15B): POLL türündeki etkinlikte tek soru, 2–10 seçenek. Organizatör ilk oya kadar
 * değiştirebilir. Oylama yalnız etkinlik sürerken açıktır; her kullanıcının tek oyu vardır ve bitişe kadar
 * değiştirilebilir. Sonuçlar yalnız etkinlik tamamlanınca görünür; kimin ne oy verdiği hiç gösterilmez.
 */
@Service
public class PollService {

	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	private final EventPollRepository pollRepository;
	private final EventAccess eventAccess;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public PollService(EventPollRepository pollRepository, EventAccess eventAccess, CurrentUserPort currentUser,
			Clock clock) {
		this.pollRepository = pollRepository;
		this.eventAccess = eventAccess;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/** Oylamayı oluşturur ya da (oy yokken) tümüyle değiştirir. */
	@Transactional
	public PollResponse savePoll(UUID eventId, PollRequest request) {
		UUID userId = currentUser.requireUserId();
		Event event = eventAccess.lockOwned(eventId, userId);
		Instant now = Instant.now(clock);
		requireEditable(event, now);
		List<String> labels = request.strippedOptions();
		if (labels.stream().map(PollService::fold).distinct().count() != labels.size()) {
			throw new EventRuleViolationException(EventRuleViolationException.Code.POLL_OPTIONS_NOT_UNIQUE);
		}
		Optional<EventPoll> existing = pollRepository.findByEventId(eventId);
		if (existing.isPresent()) {
			if (pollRepository.hasVotes(existing.get().getId())) {
				throw new EventStateConflictException(EventStateConflictException.Reason.POLL_LOCKED);
			}
			pollRepository.delete(existing.get());
			pollRepository.flush();
		}
		EventPoll saved = pollRepository.saveAndFlush(
				EventPoll.create(eventId, request.question().strip(), labels, now));
		return view(saved, event, userId, now);
	}

	/** Oylamayı oturum sahibinin tercihi ve mevcut zamanla birlikte okur. */
	@Transactional(readOnly = true)
	public PollResponse getPoll(UUID eventId) {
		UUID userId = currentUser.requireUserId();
		Event event = eventAccess.require(eventId);
		return view(requirePoll(eventId), event, userId, Instant.now(clock));
	}

	/** Oy verir ya da kendi oyunu değiştirir; aynı isteğin tekrarı sonucu değiştirmez. */
	@Transactional
	public PollResponse vote(UUID eventId, UUID optionId) {
		UUID userId = currentUser.requireUserId();
		Event event = eventAccess.lockShared(eventId);
		Instant now = Instant.now(clock);
		EventStatus state = event.statusAt(now);
		if (state == EventStatus.CANCELLED) {
			throw new EventStateConflictException(EventStateConflictException.Reason.EVENT_CANCELLED);
		}
		if (state != EventStatus.ACTIVE) {
			throw new EventStateConflictException(EventStateConflictException.Reason.VOTING_NOT_OPEN);
		}
		EventPoll poll = requirePoll(eventId);
		if (!poll.hasOption(optionId)) {
			throw new EventRuleViolationException(EventRuleViolationException.Code.INVALID_POLL_OPTION);
		}
		pollRepository.saveVote(poll.getId(), userId, optionId, now);
		return view(requirePoll(eventId), event, userId, now);
	}

	/** Oylama türünü ve yaşam döngüsünü denetler. Mevcut oylar ayrıca kontrol edilir. */
	private void requireEditable(Event event, Instant now) {
		if (event.getType() != EventType.POLL) {
			throw new EventStateConflictException(EventStateConflictException.Reason.NOT_A_POLL_EVENT);
		}
		EventStatus state = event.statusAt(now);
		if (state == EventStatus.CANCELLED) {
			throw new EventStateConflictException(EventStateConflictException.Reason.EVENT_CANCELLED);
		}
		if (state == EventStatus.COMPLETED) {
			throw new EventStateConflictException(EventStateConflictException.Reason.EVENT_ENDED);
		}
	}

	/** Seçeneklerin yalnız harf büyüklüğü ya da boşlukla ayrışmaması için karşılaştırma biçimi. */
	private static String fold(String label) {
		String lower = label.toLowerCase(Locale.ROOT).replace("i̇", "i");
		return WHITESPACE.matcher(lower).replaceAll(" ");
	}

	/** Etkinlikle ilişkili oylama yoksa oylamaya özgü bulunamadı hatasını üretir. */
	private EventPoll requirePoll(UUID eventId) {
		return pollRepository.findByEventId(eventId).orElseThrow(PollNotFoundException::new);
	}

	/** İzleyicinin oyunu gösterir. Toplamları yalnız tamamlanmış etkinlikte sorgular. */
	private PollResponse view(EventPoll poll, Event event, UUID userId, Instant now) {
		EventStatus state = event.statusAt(now);
		return new PollResponse(event.getId(), poll.getQuestion(),
				poll.getOptions().stream().map(option -> new PollResponse.Option(option.getId(), option.getLabel()))
						.toList(),
				pollRepository.voteOf(poll.getId(), userId).orElse(null), state == EventStatus.ACTIVE,
				state == EventStatus.COMPLETED ? results(poll) : null);
	}

	/** Gruplu sayımda bulunmayan seçenekleri sıfır oyla özgün sıraya ekler. */
	private PollResponse.Results results(EventPoll poll) {
		Map<UUID, Long> counts = pollRepository.countVotes(poll.getId()).stream()
				.collect(Collectors.toMap(EventPollRepository.OptionVotes::getOptionId,
						EventPollRepository.OptionVotes::getVotes));
		ToLongFunction<UUID> votesOf = optionId -> counts.getOrDefault(optionId, 0L);
		return new PollResponse.Results(counts.values().stream().mapToLong(Long::longValue).sum(),
				poll.getOptions().stream()
						.map(option -> new PollResponse.OptionResult(option.getId(), votesOf.applyAsLong(option.getId())))
						.toList());
	}
}
