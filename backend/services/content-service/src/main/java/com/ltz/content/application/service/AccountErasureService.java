package com.ltz.content.application.service;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.application.port.ContentAuditPort;
import com.ltz.content.infrastructure.persistence.repository.ContentModerationActionRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;

/**
 * Silinen hesabın content_db'deki verisini tek transaction'da temizler (LTZ-NIS-CONT-AUTH-01):
 * <ul>
 *   <li>Yazarı olduğu tüm içerikler (yayımlanmış, kaldırılmış ve silme işaretli olanlar dahil) bağlı kayıtlarıyla kalıcı
 *       olarak silinir.</li>
 *   <li>Başkasının içeriğinde yönetici ya da moderatör olarak bıraktığı referanslar ({@code featured_by},
 *       {@code removed_by}, moderasyon kaydındaki {@code actor_id}) {@link #ERASED_ACCOUNT} ile anonimleştirilir; o içerik
 *       ve moderasyon kararı değişmez.</li>
 * </ul>
 * Denetim kaydındaki ({@code audit_logs}) aktör referansı da anonimleşir; kayıt metin ya da kişisel veri taşımaz.
 *
 * <p><b>Resmî duyuru saklama (kapalı):</b> {@code ltz.content.erasure.retain-official-announcements=true} iken yazarın
 * yayımlanmış ve moderatörce kaldırılmış resmî duyuruları silinmez, yazarları {@link #ERASED_ACCOUNT} olur; taslakları ve
 * silme işaretli satırları yine silinir. Bu davranış onaylı silme politikasını (LTZ-NIS-CONT-AUTH-01) değiştirir ve Auth
 * sahibinin teyidi gelmeden <b>açılmaz</b> (docs/service-docs/docs-content/auth-service/talep/req-03.md). Varsayılan
 * değer false'tur ve mevcut politika uygulanır.
 *
 * <p>İdempotenttir: silinecek ya da anonimleştirilecek kayıt yoksa hiçbir şey yapmaz. Başka servise çağrı yapmaz.
 */
@Service
public class AccountErasureService {

	/** Anonimleştirilmiş aktör referansı (nil UUID): hiçbir hesaba ait değildir. */
	static final UUID ERASED_ACCOUNT = new UUID(0L, 0L);

	private final ContentRepository contentRepository;
	private final ContentModerationActionRepository actionRepository;

	private final ContentAuditPort auditPort;
	private final boolean retainOfficialAnnouncements;

	public AccountErasureService(ContentRepository contentRepository, ContentModerationActionRepository actionRepository,
			ContentAuditPort auditPort,
			@Value("${ltz.content.erasure.retain-official-announcements:false}") boolean retainOfficialAnnouncements) {
		this.contentRepository = contentRepository;
		this.actionRepository = actionRepository;
		this.auditPort = auditPort;
		this.retainOfficialAnnouncements = retainOfficialAnnouncements;
	}

	@Transactional
	public void erase(UUID accountId) {
		if (retainOfficialAnnouncements) {
			contentRepository.anonymizeOfficialAnnouncements(accountId, ERASED_ACCOUNT);
		}
		contentRepository.eraseByAuthorId(accountId);
		contentRepository.replaceFeaturedBy(accountId, ERASED_ACCOUNT);
		contentRepository.replaceRemovedBy(accountId, ERASED_ACCOUNT);
		actionRepository.replaceActor(accountId, ERASED_ACCOUNT);
		auditPort.anonymizeActor(accountId, ERASED_ACCOUNT);
	}
}
