package com.ltz.content.infrastructure.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.application.port.ContentAuditPort;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.enums.ContentType;

/**
 * {@link ContentAuditPort}'un {@code audit_logs} uygulaması. {@code MANDATORY}: kayıt işlemle birlikte yazılır, işlem geri
 * alınırsa kayıt da geri alınır. Metadata'ya yalnız sabit enum adı girer (kullanıcı metni yazılmaz).
 */
@Component
public class JdbcContentAuditLog implements ContentAuditPort {

	private final JdbcClient jdbc;

	public JdbcContentAuditLog(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Yönetici işlemini denetim kaydı olarak ekler. Rol sabit {@code ADMIN}, hedef türü {@code CONTENT}'tir; içerik türü
	 * {@code metadata} jsonb alanına yalnız enum adıyla girer.
	 */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void append(UUID adminId, ContentAuditAction action, UUID contentId, ContentType contentType, Instant now) {
		jdbc.sql("""
				insert into audit_logs (id, actor_id, actor_role, action, target_type, target_id, metadata, created_at)
				values (:id, :actorId, 'ADMIN', :action, 'CONTENT', :targetId,
				        jsonb_build_object('contentType', cast(:contentType as text)), :createdAt)
				""")
				.param("id", UUID.randomUUID())
				.param("actorId", adminId)
				.param("action", action.name())
				.param("targetId", contentId)
				.param("contentType", contentType.name())
				.param("createdAt", now.atOffset(ZoneOffset.UTC))
				.update();
	}

	/**
	 * Hesap silme: kişinin denetim kayıtlarındaki {@code actor_id} yer tutucu kimlikle değişir; kayıtlar silinmez. Etkilenen satır
	 * sayısını döndürür.
	 */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public int anonymizeActor(UUID accountId, UUID replacement) {
		return jdbc.sql("update audit_logs set actor_id = :replacement where actor_id = :accountId")
				.param("replacement", replacement)
				.param("accountId", accountId)
				.update();
	}
}
