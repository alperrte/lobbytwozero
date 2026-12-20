package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.CampaignRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.port.CurrentUserPort;
import com.ltz.content.domain.entity.Content;
import com.ltz.content.domain.entity.ContentCategory;
import com.ltz.content.domain.entity.ContentCategoryAssignment;
import com.ltz.content.domain.entity.ContentCategoryAssignmentId;
import com.ltz.content.domain.enums.ContentAuditAction;
import com.ltz.content.domain.exception.AdministratorRequiredException;
import com.ltz.content.domain.exception.ContentNotEditableException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
import com.ltz.content.infrastructure.persistence.repository.ContentCategoryAssignmentRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentCategoryRepository;
import com.ltz.content.infrastructure.persistence.repository.ContentRepository;

/**
 * Kampanya içeriği (FR-CONT-02). Yalnız {@code ADMIN}, yönetebildiği içeriği (kendi içeriği ya da herhangi bir resmî
 * duyuru) kampanya yapar. Kampanya olmak ile {@code CAMPAIGN} kategorisi tek kaynaktan yönetilir: bu servis geçerlilik
 * tarihlerini yazarken kategoriyi atar, kampanyayı kaldırırken kategoriyi de kaldırır. Fiyat ya da indirim alanı yoktur
 * (donanım kampanyaları hardware-service'in, oyun fiyatları game-service'in alanıdır). Süresi dolan kampanya yayında kalır;
 * yalnız kampanya durumu {@code CampaignStatus.EXPIRED} olur (içeriğin {@code ContentStatus} değeri değişmez). Kullanıcıların
 * diğer haberleri oluşturma ve yayımlama hakları etkilenmez.
 */
@Service
public class ContentCampaignService {

	private final ContentRepository contentRepository;
	private final ContentCategoryRepository categoryRepository;
	private final ContentCategoryAssignmentRepository assignmentRepository;
	private final ContentAccess contentAccess;
	private final ContentViewAssembler viewAssembler;
	private final ContentAuditRecorder audit;
	private final CurrentUserPort currentUser;
	private final Clock clock;

	public ContentCampaignService(ContentRepository contentRepository, ContentCategoryRepository categoryRepository,
			ContentCategoryAssignmentRepository assignmentRepository, ContentAccess contentAccess,
			ContentViewAssembler viewAssembler, ContentAuditRecorder audit, CurrentUserPort currentUser, Clock clock) {
		this.contentRepository = contentRepository;
		this.categoryRepository = categoryRepository;
		this.assignmentRepository = assignmentRepository;
		this.contentAccess = contentAccess;
		this.viewAssembler = viewAssembler;
		this.audit = audit;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/**
	 * İçeriği kampanya yapar ya da tarihlerini günceller. Kampanya değilse {@code CAMPAIGN} kategorisi de atanır (kategori
	 * ile kampanya birlikte değişir). Aynı tarihlerle tekrar çağrı etkisizdir ve denetim kaydı yazmaz.
	 *
	 * @throws InvalidContentRequestException bitiş geçmişteyse, başlangıç bitişten önce değilse ya da kategori sınırı
	 *         doluysa (400)
	 */
	@Transactional
	public ContentResponse schedule(UUID contentId, CampaignRequest request) {
		Content content = editable(contentId);
		Instant now = Instant.now(clock);
		// timestamptz mikrosaniye saklar; karşılaştırma ve eşitlik saklanacak değerle yapılır.
		Instant endsAt = request.endsAt().truncatedTo(ChronoUnit.MILLIS);
		Instant startsAt = request.startsAt() == null ? null : request.startsAt().truncatedTo(ChronoUnit.MILLIS);
		if (!endsAt.isAfter(now)) {
			throw new InvalidContentRequestException("The campaign end must be in the future.");
		}
		if (startsAt != null && !startsAt.isBefore(endsAt)) {
			throw new InvalidContentRequestException("The campaign start must be before its end.");
		}
		// Kategori yalnız ilk kez kampanya olurken atanır; tarih güncellemesi kategoriyi yeniden eklemez.
		if (!content.isCampaign()) {
			assignCampaignCategory(contentId);
		}
		if (content.scheduleCampaign(startsAt, endsAt, now)) {
			contentRepository.save(content);
			audit.recordIfAudited(content, ContentAuditAction.CAMPAIGN_SET);
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/** Kampanya olmayan içerikte etkisizdir. */
	@Transactional
	public ContentResponse remove(UUID contentId) {
		Content content = editable(contentId);
		if (content.isCampaign()) {
			// Kayıt, içerik hâlâ kampanyayken yazılır.
			audit.recordIfAudited(content, ContentAuditAction.CAMPAIGN_REMOVE);
			content.clearCampaign(Instant.now(clock));
			contentRepository.save(content);
			assignmentRepository.deleteById(new ContentCategoryAssignmentId(contentId, campaignCategory().getId()));
		}
		return viewAssembler.assemble(content, content.getDefaultLocale());
	}

	/**
	 * Kampanya işlemleri için içeriği satır kilidiyle yükler ve düzenleme hakkını denetler. Sıra: düzenleme hakkı,
	 * yönetici rolü, içerik durumu. Kampanya yalnız yöneticiye açık olduğundan sıra, {@link ContentAccess#requireEditable}
	 * ile farklıdır ve o yardımcı kullanılmaz.
	 */
	private Content editable(UUID contentId) {
		Content content = contentAccess.loadManageableForUpdate(contentId, currentUser.requireUserId());
		ContentAccess.requireEditRights(content, currentUser.hasAdminRole());
		if (!currentUser.hasAdminRole()) {
			throw new AdministratorRequiredException();
		}
		if (!content.isEditableByOwner()) {
			throw new ContentNotEditableException();
		}
		return content;
	}

	/** Kampanya kategorisi de içerik başına kategori sınırına dahildir; sınır doluysa önce bir kategori kaldırılmalıdır. */
	private void assignCampaignCategory(UUID contentId) {
		if (assignmentRepository.findCodesByContentIds(List.of(contentId))
				.size() >= ContentCategoryAssignment.MAX_PER_CONTENT) {
			throw new InvalidContentRequestException("Remove a category first: the campaign category counts towards the "
					+ ContentCategoryAssignment.MAX_PER_CONTENT + " category limit.");
		}
		assignmentRepository.save(ContentCategoryAssignment.of(contentId, campaignCategory().getId()));
	}

	/** {@code CAMPAIGN} kategorisi tohum veridir (migration); yoksa kurulum bozuktur (500). */
	private ContentCategory campaignCategory() {
		return categoryRepository.findByCodeIn(List.of(ContentCategory.CAMPAIGN_CODE)).stream().findFirst()
				.orElseThrow(() -> new IllegalStateException("The campaign category is missing."));
	}
}
