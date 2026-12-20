package com.ltz.community.domain.exception;

/** Forum konusu kuralı ihlali (ör. yeni konu başlıksız açılamaz); 422 ile yanıtlanır. */
public class ForumTopicRuleException extends RuntimeException {

	public ForumTopicRuleException(String message) {
		super(message);
	}
}
