package com.ltz.admin.api.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.admin.application.service.CommunityModeration;
import com.ltz.admin.application.service.CommunityModeration.Action;
import com.ltz.admin.application.service.CommunityModeration.Case;
import com.ltz.admin.application.service.CommunityModeration.Decision;
import com.ltz.admin.application.service.CommunityModeration.TargetType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

@RestController
public class ModerationController {
    private final CommunityModeration moderation;

    public ModerationController(CommunityModeration moderation) { this.moderation = moderation; }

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

    @PostMapping("/internal/events")
    public EventResult receive(@Valid @RequestBody ReportEvent event, @AuthenticationPrincipal Jwt service) {
        String producer = event.producer();
        boolean fromCommunity = "svc:community-service".equals(service.getSubject())
                && CommunityModeration.COMMUNITY_SOURCE.equals(producer);
        boolean fromContent = "svc:content-service".equals(service.getSubject())
                && CommunityModeration.CONTENT_SOURCE.equals(producer);
        if (!fromCommunity && !fromContent) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!"ContentReported".equals(event.eventType()) || event.eventVersion() != 1) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }
        var report = event.payload();
        if (fromContent) {
            return receiveContentReport(event, report);
        }
        TargetType targetType = targetType(report.targetType());
        if (targetType == null) return new EventResult(event.eventId(), "IGNORED");
        boolean inserted = moderation.report(event.eventId(), report.reportId(), targetType, report.targetId(),
                report.targetAuthorId(), event.occurredAt());
        return new EventResult(event.eventId(), inserted ? "PROCESSED" : "DUPLICATE");
    }

    /**
     * Content'in haber ve haber yorumu raporları (V164). Haber yorumu vakası yorumun ait olduğu haberi ({@code contentId})
     * taşır; eksikse olay 400 ile reddedilir. Bilinmeyen hedef türü yok sayılır.
     */
    private EventResult receiveContentReport(ReportEvent event, ReportPayload report) {
        TargetType targetType = contentTargetType(report.targetType());
        if (targetType == null) return new EventResult(event.eventId(), "IGNORED");
        if (targetType == TargetType.NEWS_COMMENT && report.contentId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "contentId is required for NEWS_COMMENT");
        }
        UUID contextId = targetType == TargetType.NEWS_COMMENT ? report.contentId() : null;
        boolean inserted = moderation.report(event.eventId(), report.reportId(), CommunityModeration.CONTENT_SOURCE,
                targetType, report.targetId(), report.targetAuthorId(), contextId, event.occurredAt());
        return new EventResult(event.eventId(), inserted ? "PROCESSED" : "DUPLICATE");
    }

    private static TargetType contentTargetType(String value) {
        return switch (value) {
            case "NEWS" -> TargetType.NEWS;
            case "NEWS_COMMENT" -> TargetType.NEWS_COMMENT;
            default -> null;
        };
    }

    /** Community'nin gönderi ve yorum raporları vakaya dönüşür; bilinmeyen hedef türü yok sayılır. */
    private static TargetType targetType(String value) {
        return switch (value) {
            case "POST" -> TargetType.POST;
            case "COMMENT" -> TargetType.COMMENT;
            default -> null;
        };
    }

    public record DecisionRequest(@NotNull Action action, @NotBlank @Size(max = 500) String reason) { }
    public record EventResult(UUID eventId, String outcome) { }
    public record ReportEvent(@NotNull UUID eventId, @NotBlank String eventType, @Min(1) int eventVersion,
            @NotNull Instant occurredAt, @NotBlank String producer, @NotNull UUID aggregateId,
            @NotNull @Valid ReportPayload payload) { }
    /** {@code contentId} yalnız Content kaynağında gelir (haber yorumu vakasında zorunlu); Community göndermez. */
    public record ReportPayload(@NotNull UUID reportId, @NotBlank String targetType, @NotNull UUID targetId,
            @NotNull UUID targetAuthorId, @NotNull UUID reporterId, @NotBlank String reason,
            @Size(max = 500) String detail, @NotNull Instant reportedAt, UUID contentId) { }
}
