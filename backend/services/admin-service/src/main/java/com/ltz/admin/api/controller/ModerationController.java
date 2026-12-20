package com.ltz.admin.api.controller;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.ltz.admin.application.service.CommunityModeration;
import com.ltz.admin.application.service.CommunityModeration.Case;
import com.ltz.admin.application.service.CommunityModeration.Decision;
import com.ltz.admin.application.service.HardwareModerationSync;
import com.ltz.admin.domain.enums.Action;
import com.ltz.admin.domain.enums.EventOutcome;
import com.ltz.admin.domain.enums.ModerationEventType;
import com.ltz.admin.domain.enums.ModerationSource;
import com.ltz.admin.domain.enums.TargetType;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequiredArgsConstructor
public class ModerationController {
    private static final String SERVICE_SUBJECT_PREFIX = "svc:";
    private static final String INVALID_PAYLOAD = "Invalid event payload";

    private final CommunityModeration moderation;
    private final HardwareModerationSync hardwareSync;
    private final JsonMapper json;
    private final Validator validator;

    @GetMapping("/api/v1/admin/moderation/cases")
    public List<Case> cases(@RequestParam(defaultValue = "0") @Min(0) @Max(10000) int page) {
        return moderation.cases(page);
    }

    @PostMapping("/api/v1/admin/moderation/cases/{caseId}/actions")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Decision decide(@PathVariable UUID caseId, @Valid @RequestBody DecisionRequest request,
            @AuthenticationPrincipal Jwt user) {
        var roles = user.getClaimAsStringList("roles");
        String role = roles != null && roles.contains("ADMIN") ? "ADMIN" : "MODERATOR";
        return moderation.decide(caseId, UUID.fromString(user.getSubject()), role, request.action(), request.reason().strip());
    }

    /**
     * Üretici servislerin olayları. Token öznesi {@code producer} ile eşleşmezse 403, üreticinin desteklemediği olay
     * türü ya da sürüm 422, geçersiz yük 400 döner. Üreticiye ait olmayan hedef türü yok sayılır.
     */
    @PostMapping("/internal/events")
    public EventResult receive(@Valid @RequestBody InboundEvent event, @AuthenticationPrincipal Jwt service) {
        ModerationSource source = ModerationSource.of(event.producer())
                .filter(candidate -> (SERVICE_SUBJECT_PREFIX + candidate.service()).equals(service.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        ModerationEventType type = ModerationEventType.of(event.eventType())
                .filter(candidate -> source.supports(candidate) && event.eventVersion() == 1)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY));
        EventOutcome outcome = switch (type) {
            case CONTENT_REPORTED -> report(source, event);
            case DECISION_APPLIED -> applyDecision(source, event);
        };
        return new EventResult(event.eventId(), outcome);
    }

    private EventOutcome report(ModerationSource source, InboundEvent event) {
        ReportPayload report = payload(event, ReportPayload.class);
        TargetType targetType = source.targetType(report.targetType()).orElse(null);
        if (targetType == null) return EventOutcome.IGNORED;
        // Content'in haber yorumu vakası yorumun ait olduğu haberi (contentId) taşır; eksikse olay 400 ile reddedilir.
        boolean newsComment = targetType == TargetType.NEWS_COMMENT;
        if (newsComment && report.contentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "contentId is required for NEWS_COMMENT");
        }
        boolean inserted = moderation.report(new CommunityModeration.Report(event.eventId(), report.reportId(), source,
                targetType, report.targetId(), report.targetAuthorId(), event.occurredAt(), report.reportedAt(),
                newsComment ? report.contentId() : null));
        return inserted ? EventOutcome.PROCESSED : EventOutcome.DUPLICATE;
    }

    private EventOutcome applyDecision(ModerationSource source, InboundEvent event) {
        DecisionPayload decision = payload(event, DecisionPayload.class);
        TargetType targetType = source.targetType(decision.targetType()).orElse(null);
        if (targetType == null) return EventOutcome.IGNORED;
        if (decision.action() == Action.DISMISS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_PAYLOAD);
        }
        return hardwareSync.apply(new HardwareModerationSync.AppliedDecision(event.eventId(), targetType,
                decision.targetId(), decision.action(), decision.decidedAt()));
    }

    /** Zarf yükünü olay türüne özgü kayda çevirir; bilinmeyen alan ya da alan kuralı ihlali 400 döner. */
    private <T> T payload(InboundEvent event, Class<T> type) {
        T payload;
        try {
            payload = json.convertValue(event.payload(), type);
        } catch (IllegalArgumentException | JacksonException failure) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_PAYLOAD, failure);
        }
        if (!validator.validate(payload).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_PAYLOAD);
        }
        return payload;
    }

    public record DecisionRequest(@NotNull Action action, @NotBlank @Size(max = 500) String reason) { }
    public record EventResult(UUID eventId, EventOutcome outcome) { }
    public record InboundEvent(@NotNull UUID eventId, @NotBlank String eventType, @Min(1) int eventVersion,
            @NotNull Instant occurredAt, @NotBlank String producer, @NotNull UUID aggregateId,
            @NotNull Map<String, Object> payload) { }
    /** {@code contentId} yalnız Content kaynağında gelir (haber yorumu vakasında zorunlu). */
    public record ReportPayload(@NotNull UUID reportId, @NotBlank String targetType, @NotNull UUID targetId,
            @NotNull UUID targetAuthorId, @NotNull UUID reporterId, @NotBlank String reason,
            @Size(max = 500) String detail, @NotNull Instant reportedAt, UUID contentId) { }
    public record DecisionPayload(@NotBlank String targetType, @NotNull UUID targetId, @NotNull Action action,
            @NotNull Instant decidedAt) { }
}
