package com.ltz.content.application.port;

import java.time.Instant;
import java.util.UUID;

import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.enums.ContentType;

/** Sonradan değiştirilemeyen denetim kaydı ({@code audit_logs}). Kayıt, işlemle aynı transaction'da yazılır. */
public interface ContentAuditPort {

	void append(UUID adminId, ContentAuditAction action, UUID contentId, ContentType contentType, Instant now);

	/** Hesap silme: o hesabın kayıtlarındaki aktör kimliği {@code replacement} olur; başka alan değişmez. */
	int anonymizeActor(UUID accountId, UUID replacement);
}
