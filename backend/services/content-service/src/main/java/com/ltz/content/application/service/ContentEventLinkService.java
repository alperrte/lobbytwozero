package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.application.port.EventCatalogPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.enums.ContentType;
import com.ltz.content.domain.exception.AdministratorRequiredException;
import com.ltz.content.domain.exception.ContentNotEditableException;
import com.ltz.content.domain.exception.EventNotLinkableException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;

/**
 * Resmî duyuruyu bir etkinliğe bağlama (EVT-22, content ayağı). Duyuru elle yazılır; bağlantı yalnız {@code ADMIN}
 * tarafından ve yalnız {@code ANNOUNCEMENT} için kurulur. Etkinlik, event-service'in mevcut detay ucuyla ve yöneticinin
 * kendi token'ı iletilerek doğrulanır; olmayan, iptal edilmiş, tamamlanmış ya da bitiş zamanı geçmiş etkinlik reddedilir.
 * Doğrulama <b>yalnız bağlama anındadır</b>: etkinlik sonradan iptal olur ya da biterse content bunu öğrenmez, duyuru ve
 * bağlantı olduğu gibi kalır; güncel durumu arayüz event-service'ten okur. Dış çağrı transaction dışında yapılır,
 * çakışma {@code @Version} ile yakalanır.
 */
@Service
public class ContentEventLinkService {

	private final ContentRepository contentRepository;
	private final ContentAccess contentAccess;
	private final ContentViewAssembler viewAssembler;
	private final EventCatalogPort eventCatalog;
	private final ContentAuditRecorder audit;
	private final CurrentUserPort currentUser;
	private final TransactionOperations transactions;
	private final Clock clock;

	public ContentEventLinkService(ContentRepository contentRepository, ContentAccess contentAccess,
			ContentViewAssembler viewAssembler, EventCatalogPort eventCatalog, ContentAuditRecorder audit,
			CurrentUserPort currentUser, TransactionOperations transactions, Clock clock) {
		this.contentRepository = contentRepository;
		this.contentAccess = contentAccess;
		this.viewAssembler = viewAssembler;
		this.eventCatalog = eventCatalog;
		this.audit = audit;
		this.currentUser = currentUser;
		this.transactions = transactions;
		this.clock = clock;
	}

	/**
	 * Duyuruyu etkinliğe bağlar. Aynı etkinliğe yeniden bağlama etkisizdir ve etkinlik tekrar sorulmaz. Bu metot bilerek
	 * {@code @Transactional} değildir: event-service çağrısı yavaş olabilir ve bağlantı havuzu küçüktür; yalnız kısa yazma
	 * {@link TransactionOperations} ile ayrı bir transaction'da yapılır. Aynı duyuruya eşzamanlı yazım {@code @Version} ile
	 * yakalanır.
	 *
	 * @throws EventNotLinkableException etkinlik yok, iptal, tamamlanmış ya da bitmişse (422)
	 */
	public ContentResponse link(UUID contentId, UUID eventId) {
		// Yetki ve tür denetimi dış çağrıdan önce yapılır: yetkisiz çağıran event-service'e istek attıramaz.
		Content content = requireLinkable(contentAccess.loadManageable(contentId, currentUser.requireUserId()));
		if (!eventId.equals(content.getEventId())) {
			if (!eventCatalog.isLinkable(eventId)) {
				throw new EventNotLinkableException();
			}
			content.linkEvent(eventId, Instant.now(clock));
			// Kayıt ve denetim kaydı tek transaction'dadır: biri yazılıp diğeri yazılmamış durumda kalmaz.
			transactions.executeWithoutResult(status -> {
				contentRepository.save(content);
				audit.recordIfAudited(content, ContentAuditAction.EVENT_LINK);
			});
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * Duyurunun etkinlik bağlantısını kaldırır; bağlı etkinlik yoksa etkisizdir. Dış çağrı olmadığından yükleme, değişiklik
	 * ve denetim kaydı tek transaction içindedir ve duyuru satırı kilitlenir.
	 */
	public ContentResponse unlink(UUID contentId) {
		return transactions.execute(status -> {
			Content content = requireLinkable(
					contentAccess.loadManageableForUpdate(contentId, currentUser.requireUserId()));
			if (content.unlinkEvent(Instant.now(clock))) {
				contentRepository.save(content);
				audit.recordIfAudited(content, ContentAuditAction.EVENT_UNLINK);
			}
			return viewAssembler.assemble(content, content.getDefaultLocale());
		});
	}

	/**
	 * Bağlama/kaldırma ön koşulları, sırasıyla: düzenleme hakkı, yönetici rolü, duyuru türü ve düzenlenebilir durum.
	 * İlk başarısız denetimin hatası döner. Burada {@link ContentAccess#requireEditable} kullanılmaz: araya yönetici ve
	 * tür denetimleri girdiği için sıra farklıdır.
	 */
	private Content requireLinkable(Content content) {
		ContentAccess.requireEditRights(content, currentUser.hasAdminRole());
		if (!currentUser.hasAdminRole()) {
			throw new AdministratorRequiredException();
		}
		if (content.getType() != ContentType.ANNOUNCEMENT) {
			throw new InvalidContentRequestException("Only official announcements can be linked to an event.");
		}
		if (!content.isEditableByOwner()) {
			throw new ContentNotEditableException();
		}
		return content;
	}
}
