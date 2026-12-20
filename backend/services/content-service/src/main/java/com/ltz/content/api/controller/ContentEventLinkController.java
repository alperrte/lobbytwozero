package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.LinkEventRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.service.ContentEventLinkService;

import jakarta.validation.Valid;

/** Resmî duyurunun etkinlik bağlantısı (EVT-22, content ayağı); yalnız ADMIN. */
@RestController
@RequestMapping("/api/v1/content/contents/{contentId}/event")
public class ContentEventLinkController {

	private final ContentEventLinkService eventLinkService;

	public ContentEventLinkController(ContentEventLinkService eventLinkService) {
		this.eventLinkService = eventLinkService;
	}

	/** Resmî duyuruyu etkinliğe bağlar. Yalnız ADMIN; etkinlik event-service'te doğrulanır (ulaşılamazsa 503, uygun değilse 422). */
	@PutMapping
	public ContentResponse link(@PathVariable UUID contentId, @Valid @RequestBody LinkEventRequest request) {
		return eventLinkService.link(contentId, request.eventId());
	}

	/** Etkinlik bağlantısını kaldırır; yalnız ADMIN. Bağlantı yoksa etkisizdir. */
	@DeleteMapping
	public ContentResponse unlink(@PathVariable UUID contentId) {
		return eventLinkService.unlink(contentId);
	}
}
