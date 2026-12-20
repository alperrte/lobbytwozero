package com.ltz.event.domain.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * POLL türündeki etkinliğin tek soruluk oylaması (EVT-20). Oylama yalnız etkinlik sürerken açıktır; soru ve
 * seçenekler ilk oydan sonra değiştirilemez (kural servis katmanında, etkinlik satırı kilitliyken denetlenir). Oylar
 * entity olarak yüklenmez; kimin neye oy verdiği hiçbir yanıtta dönmez.
 */
@Entity
@Table(name = "event_polls")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventPoll {

	public static final int QUESTION_MAX_LENGTH = 200;
	public static final int MIN_OPTIONS = 2;
	public static final int MAX_OPTIONS = 10;

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@Column(name = "event_id", nullable = false, updatable = false)
	private UUID eventId;

	@Column(nullable = false, length = QUESTION_MAX_LENGTH)
	private String question;

	@OneToMany(mappedBy = "poll", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
	@OrderBy("position")
	private List<EventPollOption> options = new ArrayList<>();

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	private Long version;

	/** Metinler çağıran tarafından kırpılmış ve doğrulanmış olmalıdır; seçenek sırası korunur. */
	public static EventPoll create(UUID eventId, String question, List<String> labels, Instant now) {
		EventPoll poll = new EventPoll();
		poll.eventId = eventId;
		poll.question = question;
		poll.createdAt = now.truncatedTo(ChronoUnit.MILLIS);
		poll.updatedAt = poll.createdAt;
		for (int position = 0; position < labels.size(); position++) {
			poll.options.add(EventPollOption.of(poll, position, labels.get(position)));
		}
		return poll;
	}

	/** Başka bir oylamanın seçeneğine oy verilmesini önlemek için üyeliği denetler. */
	public boolean hasOption(UUID optionId) {
		return options.stream().anyMatch(option -> option.getId().equals(optionId));
	}

	public List<EventPollOption> getOptions() {
		return Collections.unmodifiableList(options);
	}
}
