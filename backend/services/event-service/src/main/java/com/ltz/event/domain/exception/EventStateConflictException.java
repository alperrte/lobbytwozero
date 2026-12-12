package com.ltz.event.domain.exception;

/** Yönetim ya da oylama isteği etkinliğin mevcut durumuyla çelişir (409). {@link Reason} sabit istemci kodudur. */
public class EventStateConflictException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public enum Reason {
		EVENT_CANCELLED("This event has been cancelled."),
		EVENT_ENDED("This event has already ended."),
		EVENT_ALREADY_STARTED("This event has already started and can no longer be changed."),
		CAPACITY_BELOW_PARTICIPANTS("Capacity cannot be lower than the current number of participants."),
		NOT_A_POLL_EVENT("Only events of type POLL can have a poll."),
		POLL_LOCKED("The poll cannot be changed after the first vote."),
		VOTING_NOT_OPEN("Voting is open only while the event is running.");

		private final String message;

		Reason(String message) {
			this.message = message;
		}

		String message() {
			return message;
		}
	}

	private final Reason reason;

	public EventStateConflictException(Reason reason) {
		super(reason.message());
		this.reason = reason;
	}

	public Reason getReason() {
		return reason;
	}
}
