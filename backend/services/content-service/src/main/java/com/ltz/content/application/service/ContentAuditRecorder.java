package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Component;

import com.ltz.content.application.port.ContentAuditPort;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.enums.ContentType;

/**
 * Hangi işlemin denetim kaydı gerektirdiğini tek yerde belirler: {@code ADMIN} rolündeki kullanıcının resmî duyuru ve
 * kampanya içeriğindeki her değişikliği ile bütün içeriklerde öne çıkarma ve kampanya işlemleri. Yöneticinin kendi sıradan
 * haberindeki işlemleri kayda yazılmaz. Çağıran, değişiklikle aynı transaction'dadır ve yalnız gerçekten değişiklik
 * olduğunda çağırır; silme ve kampanya kaldırma için değişiklikten <b>önce</b> çağrılması sorun değildir (aynı
 * transaction).
 */
@Component
public class ContentAuditRecorder {

	private final ContentAuditPort auditPort;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ContentAuditRecorder(ContentAuditPort auditPort, CurrentUserPort currentUser, Clock clock) {
		this.auditPort = auditPort;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * İşlem denetime tabiyse kaydı {@code audit_logs}'a ekler; değilse sessizce döner. Önce rol bakılır: yönetici olmayan
	 * kullanıcının işlemi hiçbir koşulda denetim kaydı üretmez.
	 */
	public void recordIfAudited(Content content, ContentAuditAction action) {
		if (currentUser.hasAdminRole() && isAudited(content, action)) {
			auditPort.append(currentUser.requireUserId(), action, content.getId(), content.getType(), Instant.now(clock));
		}
	}

	/** Resmî duyuru ve kampanya içeriğindeki her işlem ile, içerik türünden bağımsız öne çıkarma ve kampanya işlemleri. */
	private static boolean isAudited(Content content, ContentAuditAction action) {
		return content.getType() == ContentType.ANNOUNCEMENT || content.isCampaign()
				|| action == ContentAuditAction.FEATURE || action == ContentAuditAction.UNFEATURE
				|| action == ContentAuditAction.CAMPAIGN_SET || action == ContentAuditAction.CAMPAIGN_REMOVE;
	}
}
