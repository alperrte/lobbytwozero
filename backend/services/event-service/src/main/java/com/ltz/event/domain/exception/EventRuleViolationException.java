package com.ltz.event.domain.exception;

/** İstek biçimce geçerli ama bir Event iş kuralını karşılamıyor (422). {@link Code} sabit istemci kodudur. */
public class EventRuleViolationException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public enum Code {
		POLL_OPTIONS_NOT_UNIQUE("Poll options must be different from each other."),
		INVALID_POLL_OPTION("The selected option does not belong to this poll."),
		CALENDAR_TOO_BUSY("There are too many events in this range. Use a shorter range or add filters.");

		private final String message;

		Code(String message) {
			this.message = message;
		}

		String message() {
			return message;
		}
	}

	private final Code code;

	public EventRuleViolationException(Code code) {
		super(code.message());
		this.code = code;
	}

	public Code getCode() {
		return code;
	}
}
