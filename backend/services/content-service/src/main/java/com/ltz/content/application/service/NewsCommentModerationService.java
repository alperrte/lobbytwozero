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
import com.ltz.content.domain.entity.ContentModerationAction;
import com.ltz.content.domain.enums.ModerationActionType;
import com.ltz.content.domain.enums.ModeratorRole;
import com.ltz.content.domain.exception.InsufficientModerationAuthorityException;
import com.ltz.content.domain.exception.InvalidContentRequestException;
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

	/** Değişiklik uygulandıysa {@code true}; yorum yoksa ya da durumu karara zaten uygunsa etkisiz ({@code false}). */
	@Transactional
	public boolean applyDecision(UUID commentId, ModerationActionType action, UUID moderatorId, ModeratorRole moderatorRole,
			String reason, UUID eventId) {
		if (moderatorRole == null) {
			throw new InsufficientModerationAuthorityException();
		}
		String cleanReason = cleanReason(reason);
		Optional<ContentComment> found = commentRepository.findByIdForUpdate(commentId);
		if (found.isEmpty()) {
			return false;
		}
		ContentComment comment = found.get();
		boolean remove = action == ModerationActionType.REMOVE;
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
		interactions.adjustCommentCount(comment.getContentId(), remove ? -1 : 1);
		reports.recordCommentDecision(commentId, comment.getContentId(), action, moderatorId, moderatorRole, cleanReason,
				eventId, now);
		return true;
	}

	private static String cleanReason(String raw) {
		String reason = raw == null ? "" : raw.strip();
		if (reason.isEmpty() || reason.length() > ContentModerationAction.REASON_MAX_LENGTH) {
			throw new InvalidContentRequestException("The reason must be 1-" + ContentModerationAction.REASON_MAX_LENGTH
					+ " characters.");
		}
		return reason;
	}
}
