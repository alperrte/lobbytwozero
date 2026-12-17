package com.ltz.notification.api.controller;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.notification.api.dto.request.InboundEventRequest;
import com.ltz.notification.api.dto.response.InboundEventResult;
import com.ltz.notification.application.port.InboundEvent;
import com.ltz.notification.application.service.InboundEventService;
import com.ltz.notification.infrastructure.security.TokenClaims;

import jakarta.validation.Valid;

/**
 * Üretici servislerden olay alımı (iç uç). Yalnız {@code scope=events:ingest} taşıyan, bu servise ({@code aud}) düzenlenmiş
 * servis token'ı kabul edilir (bkz. SecurityConfig). Zarftaki {@code producer} token'ın çağıranıyla
 * ({@code sub=svc:<producer>}) aynı olmalıdır; böylece bir servis başka bir servisin adına olay yayınlayamaz.
 * Yanıt, transaction commit edildikten sonra döner: 200 alan üretici olayı teslim edilmiş sayabilir.
 */
@RestController
public class InternalEventController {

	private final InboundEventService inboundEventService;

	public InternalEventController(InboundEventService inboundEventService) {
		this.inboundEventService = inboundEventService;
	}

	@PostMapping(InternalApiPaths.EVENTS)
	public InboundEventResult receive(@Valid @RequestBody InboundEventRequest request,
			@AuthenticationPrincipal Jwt token) {
		if (!(TokenClaims.SERVICE_SUBJECT_PREFIX + request.producer()).equals(token.getSubject())) {
			throw new AccessDeniedException("The service token does not belong to the event producer");
		}
		InboundEvent event = new InboundEvent(request.eventId(), request.eventType(), request.eventVersion(),
				request.occurredAt(), request.producer(), request.aggregateId(), request.payload());
		return new InboundEventResult(request.eventId(), inboundEventService.handle(event));
	}
}
