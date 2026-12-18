package com.ltz.admin.api.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.admin.api.dto.request.InboundEventRequest;
import com.ltz.admin.application.service.ContentReportIngestService;
import com.ltz.admin.domain.exception.AdminErrorCode;
import com.ltz.admin.domain.exception.AdminException;
import com.ltz.admin.infrastructure.security.TokenClaims;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Servisler arası olay girişi (Gateway'e açık değil). Token'ın çağıranı zarftaki {@code producer} ile aynı olmalıdır.
 * Yalnız community-service {@code ContentReported} v1 kabul edilir; desteklenmeyen olay 422 döner: kabul edilmiş
 * sayılmaz, üreticide kalır. Başarı 204'tür ve yalnız kayıt commit edildikten sonra döner.
 */
@RestController
@RequiredArgsConstructor
public class InternalEventController {

    private final ContentReportIngestService contentReports;

    @PostMapping("/internal/events")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(@Valid @RequestBody InboundEventRequest event, @AuthenticationPrincipal Jwt token) {
        if (!(TokenClaims.SERVICE_SUBJECT_PREFIX + event.producer()).equals(token.getSubject())) {
            throw new AccessDeniedException("The service token does not belong to the declared producer");
        }
        if (event.eventVersion() != 1 || !ContentReportIngestService.PRODUCER.equals(event.producer())
                || !ContentReportIngestService.CONTENT_REPORTED.equals(event.eventType())) {
            throw new AdminException(AdminErrorCode.UNSUPPORTED_EVENT);
        }
        contentReports.handle(event.eventId(), event.aggregateId(), event.payload());
    }
}
