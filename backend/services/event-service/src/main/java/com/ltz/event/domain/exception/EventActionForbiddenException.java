package com.ltz.event.domain.exception;

/** Kullanıcı bu etkinlikte istenen işlemi yapamaz (403): sahiplik ya da görünürlük kuralı. */
public class EventActionForbiddenException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private EventActionForbiddenException(String message) {
		super(message);
	}

	/** Güncelleme, iptal ve oylama yönetimi yalnız organizatöre aittir. */
	public static EventActionForbiddenException notOrganizer() {
		return new EventActionForbiddenException("Only the organizer can manage this event.");
	}

	/** Katılımcı listesi organizatöre, katılımcılara, MODERATOR ve ADMIN'e açıktır. */
	public static EventActionForbiddenException participantListHidden() {
		return new EventActionForbiddenException("You cannot see the participants of this event.");
	}
}
