package com.ltz.admin.application.service;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ltz.admin.domain.exception.AdminErrorCode;
import com.ltz.admin.domain.exception.AdminException;
import com.ltz.admin.infrastructure.persistence.repository.ContentReportRepository;
import com.ltz.admin.infrastructure.persistence.repository.ContentReportRepository.Receipt;

import lombok.RequiredArgsConstructor;

/**
 * {@code ContentReported} v1 (community-service, COM-16): raporun alındığı kaydedilir. Moderasyon kuyruğu, karar ve
 * denetim kaydı Community'de kalır (yönetim paneli {@code /api/v1/community/admin/**} uçlarını kullanır); burada durum
 * tutulmadığından iki serviste çelişen moderasyon kaydı oluşmaz. Yük inbox kaydından önce doğrulanır; olay
 * {@code eventId} ile, rapor {@code reportId} ile bir kez kaydedilir. Kişisel alanlar okunmaz ve saklanmaz.
 */
@Service
@RequiredArgsConstructor
public class ContentReportIngestService {

    public static final String PRODUCER = "community-service";
    public static final String CONTENT_REPORTED = "ContentReported";

    private static final Set<String> TARGET_TYPES = Set.of("POST", "COMMENT");
    private static final Set<String> REASONS = Set.of("SPAM", "HARASSMENT", "HATE_SPEECH", "SEXUAL_CONTENT",
            "VIOLENCE", "ILLEGAL_CONTENT", "MISINFORMATION", "OTHER");
    private static final int UUID_LENGTH = 36;
    private static final int MAX_INSTANT_LENGTH = 40;

    private final ContentReportRepository reports;
    private final Clock clock;

    @Transactional
    public void handle(UUID eventId, UUID aggregateId, Map<String, Object> payload) {
        UUID reportId = uuid(payload.get("reportId"));
        if (!reportId.equals(aggregateId)) {
            throw invalid();
        }
        Receipt receipt = new Receipt(reportId, PRODUCER, oneOf(payload.get("targetType"), TARGET_TYPES),
                uuid(payload.get("targetId")), oneOf(payload.get("reason"), REASONS),
                instant(payload.get("reportedAt")));
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (reports.rememberEvent(eventId, CONTENT_REPORTED, PRODUCER, now)) {
            reports.addReceipt(receipt, eventId, now);
        }
    }

    private static String oneOf(Object value, Set<String> allowed) {
        if (value instanceof String text && allowed.contains(text)) {
            return text;
        }
        throw invalid();
    }

    private static UUID uuid(Object value) {
        if (value instanceof String text && text.length() == UUID_LENGTH) {
            try {
                return UUID.fromString(text);
            } catch (IllegalArgumentException exception) {
                throw new AdminException(AdminErrorCode.INVALID_EVENT, exception);
            }
        }
        throw invalid();
    }

    private static Instant instant(Object value) {
        if (value instanceof String text && text.length() <= MAX_INSTANT_LENGTH) {
            try {
                return Instant.parse(text);
            } catch (DateTimeParseException exception) {
                throw new AdminException(AdminErrorCode.INVALID_EVENT, exception);
            }
        }
        throw invalid();
    }

    private static AdminException invalid() {
        return new AdminException(AdminErrorCode.INVALID_EVENT);
    }
}
