package com.ltz.event.domain.entity;

import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Oylama seçeneği (EVT-20). */
@Entity
@Table(name = "event_poll_options")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventPollOption {

	public static final int LABEL_MAX_LENGTH = 100;

	@Id
	@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "poll_id", nullable = false, updatable = false)
	private EventPoll poll;

	@Column(nullable = false)
	private short position;

	@Column(nullable = false, length = LABEL_MAX_LENGTH)
	private String label;

	/** Seçenek metnini oylamaya bağlar ve formdaki sıra bilgisini saklar. */
	static EventPollOption of(EventPoll poll, int position, String label) {
		EventPollOption option = new EventPollOption();
		option.poll = poll;
		option.position = (short) position;
		option.label = label;
		return option;
	}
}
