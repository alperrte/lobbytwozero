package com.ltz.content.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.content.api.dto.request.InboundEventRequest;
import com.ltz.content.api.dto.response.InboundEventResult;
import com.ltz.content.application.port.ContentReportPort;
import com.ltz.content.application.port.InboxPort;
import com.ltz.content.domain.entity.ContentModerationAction;
import com.ltz.content.domain.enums.InboundEventOutcome;
import com.ltz.content.domain.enums.ModerationActionType;
import com.ltz.content.domain.enums.ModeratorRole;
import com.ltz.content.domain.enums.ReportStatus;
import com.ltz.content.domain.enums.ReportTargetType;
import com.ltz.content.domain.exception.InvalidInboundEventException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Diğer servislerin content-service'e ilettiği olayları işler (docs/architecture.md §6.2). Şu an tek olay kabul edilir:
 * admin-service'in {@code ModerationActionTaken} kararı (CONT-10). Olay, inbox'ta {@code eventId} ile tekilleştirilir ve
 * etkisiyle aynı transaction'da uygulanır; böylece en az bir kez teslim edilen olay iş etkisini en fazla bir kez yaratır.
 * Üretici olay türüyle eşleşmiyorsa reddedilir. Bilinmeyen olay türü başarıyla yok sayılır; üretici sonsuz yeniden denemesin
 * diye.
 *
 * <p>Yük sözleşmesi (admin-service ile ortak, bkz. docs/api.md → CONTENT → İç olay girişi): {@code targetType} haber için
 * {@code CONTENT}, haber yorumu için {@code NEWS_COMMENT},
 * {@code targetId}, {@code action} ({@code REMOVE} | {@code RESTORE} | {@code DISMISS}); {@code REMOVE}/{@code RESTORE} için
 * ayrıca {@code moderatorId}, {@code moderatorRole} (kararı veren kullanıcının admin-service tarafından doğrulanmış
 * rolü: {@code MODERATOR} | {@code ADMIN}) ve {@code reason} zorunludur, {@code reportId} isteğe bağlıdır. Rol eksik ya da
 * tanınmıyorsa olay 400 ile reddedilir; içerik türüne göre yeterli değilse (resmî duyuru için {@code ADMIN} gerekir) 403 ile
 * reddedilir ve olay işlenmiş sayılmaz. {@code DISMISS} içeriği değiştirmez. {@code REMOVE} hedefin açık raporlarını
 * {@code RESOLVED}, {@code DISMISS} {@code DISMISSED} yapar.
 */
@Service
public class InboundEventService {

	static final String MODERATION_ACTION_TAKEN = "ModerationActionTaken";
	static final String ADMIN_PRODUCER = "admin-service";
	static final String CONTENT_TARGET = "CONTENT";
	static final String COMMENT_TARGET = "NEWS_COMMENT";
	static final String DISMISS = "DISMISS";

	/** Gerekçe uzunluğu hatası; üst sınır {@link ContentModerationAction#REASON_MAX_LENGTH}'ten kurulur (500). */
	private static final String MODERATOR_AND_REASON_REQUIRED = "moderatorId and a reason of 1-"
			+ ContentModerationAction.REASON_MAX_LENGTH + " characters are required.";

	private final InboxPort inbox;
	private final ContentModerationService moderationService;
	private final NewsCommentModerationService commentModerationService;
	private final ContentReportPort reports;
	private final Clock clock;
	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public InboundEventService(InboxPort inbox, ContentModerationService moderationService,
			NewsCommentModerationService commentModerationService, ContentReportPort reports, Clock clock) {
		this.inbox = inbox;
		this.moderationService = moderationService;
		this.commentModerationService = commentModerationService;
		this.reports = reports;
		this.clock = clock;
	}

	/**
	 * Olayı işler. Sonuç {@code IGNORED} (tanınmayan olay türü), {@code DUPLICATE} (olay daha önce işlenmiş) ya da
	 * {@code PROCESSED}'tir. Inbox kaydı, karar ve rapor kapatma tek transaction'dadır: karar reddedilirse (ör. yetersiz
	 * yetki) transaction geri alınır ve olay "işlendi" diye kaydedilmez.
	 *
	 * @throws InvalidInboundEventException üretici yetkisiz ya da yük geçersizse (400)
	 * @throws com.ltz.content.domain.exception.InsufficientModerationAuthorityException karar veren rolü içerik için
	 *         yetersizse (403)
	 */
	@Transactional
	public InboundEventResult handle(InboundEventRequest event) {
		if (!MODERATION_ACTION_TAKEN.equals(event.eventType())) {
			return new InboundEventResult(event.eventId(), InboundEventOutcome.IGNORED);
		}
		if (!ADMIN_PRODUCER.equals(event.producer())) {
			throw new InvalidInboundEventException("The producer is not allowed to publish this event type.");
		}
		// Yük ayrıştırması inbox kaydından önce yapılır: geçersiz olay "işlendi" diye kaydedilmez.
		ModerationPayload payload = parse(event.payload());
		// Inbox kaydı etkiyle aynı transaction'dadır; yeniden teslim edilen olay burada elenir ve etki ikinci kez uygulanmaz.
		if (!inbox.markProcessed(event.eventId(), event.eventType(), event.producer())) {
			return new InboundEventResult(event.eventId(), InboundEventOutcome.DUPLICATE);
		}
		boolean comment = COMMENT_TARGET.equals(payload.targetType());
		// DISMISS içeriği değiştirmez; yalnız raporları kapatır. REMOVE/RESTORE hedef türüne göre ilgili servise gider.
		if (!DISMISS.equals(payload.action())) {
			ModerationActionType action = ModerationActionType.valueOf(payload.action());
			ModeratorRole role = ModeratorRole.valueOf(payload.moderatorRole());
			if (comment) {
				commentModerationService.applyDecision(payload.targetId(), action, payload.moderatorId(), role,
						payload.reason(), event.eventId());
			} else {
				moderationService.applyDecision(payload.targetId(), action, payload.moderatorId(), role, payload.reason(),
						payload.reportId(), event.eventId());
			}
		}
		closeReports(comment ? ReportTargetType.NEWS_COMMENT : ReportTargetType.NEWS, payload);
		return new InboundEventResult(event.eventId(), InboundEventOutcome.PROCESSED);
	}

	/**
	 * Kararın raporlara yansıması: kaldırma hedefin açık raporlarını {@code RESOLVED}, ret {@code DISMISSED} yapar; geri alma
	 * raporlara dokunmaz (zaten kapanmıştır).
	 */
	private void closeReports(ReportTargetType targetType, ModerationPayload payload) {
		if (DISMISS.equals(payload.action())) {
			reports.closeOpen(targetType, payload.targetId(), ReportStatus.DISMISSED, Instant.now(clock));
		} else if (ModerationActionType.REMOVE.name().equals(payload.action())) {
			reports.closeOpen(targetType, payload.targetId(), ReportStatus.RESOLVED, Instant.now(clock));
		}
	}

	/** Yükü ayrıştırır ve doğrular; DISMISS dışındaki kararlar için moderatör ve gerekçe de zorunludur. */
	private ModerationPayload parse(Map<String, Object> raw) {
		ModerationPayload payload = convert(raw);
		requireTarget(payload);
		if (!DISMISS.equals(payload.action())) {
			requireDecision(payload);
		}
		return payload;
	}

	/** Ham haritayı tipli yüke çevirir; çevrilemeyen yük (ör. geçersiz UUID) 400 olur ve ayrıntı sızdırılmaz. */
	private ModerationPayload convert(Map<String, Object> raw) {
		try {
			return jsonMapper.convertValue(raw, ModerationPayload.class);
		} catch (JacksonException | IllegalArgumentException _) {
			throw new InvalidInboundEventException("The event payload is invalid.");
		}
	}

	/** Hedef türü tanınmalı; hedef kimliği ve eylem bulunmalıdır. */
	private static void requireTarget(ModerationPayload payload) {
		boolean knownTarget = CONTENT_TARGET.equals(payload.targetType()) || COMMENT_TARGET.equals(payload.targetType());
		if (!knownTarget || payload.targetId() == null || payload.action() == null) {
			throw new InvalidInboundEventException(
					"targetType must be CONTENT or NEWS_COMMENT, and targetId and action are required.");
		}
	}

	/** REMOVE/RESTORE: eylem tanınmalı, karar veren moderatör ve 1-500 karakterlik gerekçe bulunmalı. */
	private static void requireDecision(ModerationPayload payload) {
		if (!isNameOf(ModerationActionType.values(), payload.action())) {
			throw new InvalidInboundEventException("action must be one of REMOVE, RESTORE, DISMISS.");
		}
		if (payload.moderatorId() == null || !isValidReason(payload.reason())) {
			throw new InvalidInboundEventException(MODERATOR_AND_REASON_REQUIRED);
		}
		if (!isNameOf(ModeratorRole.values(), payload.moderatorRole())) {
			throw new InvalidInboundEventException("moderatorRole must be MODERATOR or ADMIN.");
		}
	}

	private static boolean isValidReason(String reason) {
		return reason != null && !reason.isBlank() && reason.strip().length() <= ContentModerationAction.REASON_MAX_LENGTH;
	}

	/**
	 * Metin, verilen enum değerlerinden birinin adı mı. {@code valueOf} yerine döngü kullanılır: bilinmeyen ya da null değer
	 * istisna değil {@code false} döndürür, böylece 400 mesajı kontrollü üretilir.
	 */
	private static boolean isNameOf(Enum<?>[] values, String name) {
		for (Enum<?> value : values) {
			if (value.name().equals(name)) {
				return true;
			}
		}
		return false;
	}

	/** {@code ModerationActionTaken} yükü (hedef: haber {@code CONTENT} ya da haber yorumu {@code NEWS_COMMENT}). */
	record ModerationPayload(String targetType, UUID targetId, String action, UUID moderatorId, String moderatorRole,
			String reason, UUID reportId) {
	}
}
