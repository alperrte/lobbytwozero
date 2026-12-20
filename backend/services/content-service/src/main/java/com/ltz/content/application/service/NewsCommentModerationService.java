package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.application.port.ContentInteractionPort;
import com.ltz.content.application.port.ContentReportPort;
import com.ltz.content.domain.entity.ContentComment;
import com.ltz.content.domain.enums.ModerationActionType;
import com.ltz.content.domain.enums.ModeratorRole;
import com.ltz.content.domain.exception.InsufficientModerationAuthorityException;
import com.ltz.content.infrastructure.persistence.repository.ContentCommentRepository;

/**
 * Haber yorumu için admin-service moderasyon kararı ({@code ModerationActionTaken}, hedef {@code NEWS_COMMENT}). Kaldırma
 * görünür yorumu {@code REMOVED} yapar (metin saklanır, okuma yollarında gösterilmez) ve yorum sayacını düşürür; geri alma
 * yalnız moderasyonla kaldırılmış yorumu görünür yapar. Yazarınca silinmiş yorum geri gelmez. Her uygulanan karar
 * {@code content_comment_moderation_actions} tablosuna yazılır.
 */
@Service
public class NewsCommentModerationService {

	private final ContentCommentRepository commentRepository;
	private final ContentInteractionPort interactions;
	private final ContentReportPort reports;
	private final Clock clock;

	public NewsCommentModerationService(ContentCommentRepository commentRepository, ContentInteractionPort interactions,
			ContentReportPort reports, Clock clock) {
		this.commentRepository = commentRepository;
		this.interactions = interactions;
		this.reports = reports;
		this.clock = clock;
	}

	/**
	 * Admin-service'in yorum kararını uygular. Karar, yorum durumu, sayaç ve karar kaydı tek transaction'da değişir; olay
	 * yeniden teslim edilirse durum zaten karara uygun olduğundan ikinci uygulama etkisizdir (idempotent).
	 *
	 * @return değişiklik uygulandıysa {@code true}; yorum yoksa ya da durumu karara zaten uygunsa etkisiz ({@code false})
	 * @throws InsufficientModerationAuthorityException karar veren rol belirtilmemişse (olay işlenmiş sayılmaz)
	 */
	@Transactional
	public boolean applyDecision(UUID commentId, ModerationActionType action, UUID moderatorId, ModeratorRole moderatorRole,
			String reason, UUID eventId) {
		if (moderatorRole == null) {
			throw new InsufficientModerationAuthorityException();
		}
		// Gerekçe, yorum aranmadan önce doğrulanır: geçersiz gerekçeli karar hiçbir satırı değiştirmez.
		String cleanReason = ModerationReason.clean(reason);
		// Satır kilidi: aynı yoruma eşzamanlı kaldırma/geri alma kararları ve yazarın silmesi sıraya girer.
		Optional<ContentComment> found = commentRepository.findByIdForUpdate(commentId);
		if (found.isEmpty()) {
			return false;
		}
		ContentComment comment = found.get();
		boolean remove = action == ModerationActionType.REMOVE;
		// Kaldırma yalnız görünür, geri alma yalnız moderasyonla kaldırılmış yoruma uygulanır; yazarın sildiği yorum
		// (DELETED) iki durumda da eşleşmez ve geri gelmez.
		if (remove ? !comment.isVisible() : !comment.isRemoved()) {
			return false;
		}
		Instant now = Instant.now(clock);
		if (remove) {
			comment.remove(now);
		} else {
			comment.restore(now);
		}
		commentRepository.save(comment);
		// Görünür yorum sayacı durumla birlikte güncellenir: kaldırma -1, geri alma +1.
		interactions.adjustCommentCount(comment.getContentId(), remove ? -1 : 1);
		reports.recordCommentDecision(commentId, comment.getContentId(), action, moderatorId, moderatorRole, cleanReason,
				eventId, now);
		return true;
	}
}
