package com.ltz.event.api.dto.request;

import java.util.List;

import com.ltz.event.domain.entity.Event;
import com.ltz.event.domain.entity.EventPoll;
import com.ltz.event.domain.entity.EventPollOption;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Oylama tanımı (EVT-20): tek soru ve 2–10 farklı seçenek. Metinler düz metindir. */
public record PollRequest(
		@NotBlank
		@Size(max = EventPoll.QUESTION_MAX_LENGTH)
		@Pattern(regexp = Event.TITLE_ALLOWED_CHARACTERS, message = EventRequestValues.CONTROL_CHARACTERS)
		String question,
		@NotNull
		@Size(min = EventPoll.MIN_OPTIONS, max = EventPoll.MAX_OPTIONS)
		List<@NotBlank @Size(max = EventPollOption.LABEL_MAX_LENGTH) @Pattern(regexp = Event.TITLE_ALLOWED_CHARACTERS,
				message = EventRequestValues.CONTROL_CHARACTERS) String> options) {

	/** Tekillik denetimi ve kayıt aynı etiketleri kullanır. Seçeneklerin formdaki sırası korunur. */
	public List<String> strippedOptions() {
		return options.stream().map(String::strip).toList();
	}
}
