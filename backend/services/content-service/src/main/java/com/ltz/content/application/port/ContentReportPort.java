package com.ltz.content.application.port;

import java.time.Instant;
import java.util.UUID;

import com.ltz.content.domain.enums.ModerationActionType;
import com.ltz.content.domain.enums.ModeratorRole;
import com.ltz.content.domain.enums.ReportReason;
import com.ltz.content.domain.enums.ReportStatus;
import com.ltz.content.domain.enums.ReportTargetType;

/** Haber ve haber yorumu raporları ile yorum moderasyon kaydı (V200). */
public interface ContentReportPort {

	/** Yeni rapor satırı. */
	record NewReport(UUID id, ReportTargetType targetType, UUID targetId, UUID contentId, UUID reporterId,
			UUID targetAuthorId, ReportReason reason, String detail, Instant createdAt) {
	}

	/** Aynı kişinin eşzamanlı raporlarını sıraya sokar (saatlik sınır yarışta aşılmasın); çağıranın transaction'ında. */
	void lockReporter(UUID reporterId);

	/** Kişinin {@code since} anından sonraki rapor sayısı. */
	int countSince(UUID reporterId, Instant since);

	/** Raporu yazar; aynı kişi aynı hedefi daha önce raporladıysa yazmaz ve {@code false} döner. */
	boolean insert(NewReport report);

	/** Hedefin açık raporlarını verilen duruma çeker (admin kararı); güncellenen satır sayısı. */
	int closeOpen(ReportTargetType targetType, UUID targetId, ReportStatus status, Instant now);

	/** Haber yorumu moderasyon kararının değişmez kaydı. */
	void recordCommentDecision(UUID commentId, UUID contentId, ModerationActionType action, UUID actorId, ModeratorRole role,
			String reason, UUID eventId, Instant now);

	/**
	 * Hesap silme: kişinin raporları silinir; hedef yazarı olduğu raporlarda ve verdiği yorum kararlarında kimliği
	 * {@code erasedAccount} olur.
	 */
	void eraseAccount(UUID accountId, UUID erasedAccount);
}
