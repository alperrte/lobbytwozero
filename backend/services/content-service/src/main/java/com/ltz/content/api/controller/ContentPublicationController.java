package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.service.ContentPublishingService;

/**
 * Yayınlama (CONT-09) ve öne çıkarma (CONT-11) uçları. Hepsi oturum ister. "Sahibi" ifadesi bu pakette içeriği yönetebilen
 * kişidir: yazar, resmî duyuruda ayrıca her ADMIN ({@code ContentAccess}); öne çıkarma ise yalnız ADMIN'dir.
 */
@RestController
@RequestMapping("/api/v1/content/contents/{contentId}")
public class ContentPublicationController {

	private final ContentPublishingService publishingService;

	public ContentPublicationController(ContentPublishingService publishingService) {
		this.publishingService = publishingService;
	}

	/** Taslağı yayımlar. Sahibi (resmî duyuruda yalnız yönetici); yayın kuralları tüm çeviriler için denetlenir. */
	@PostMapping("/publish")
	public ContentResponse publish(@PathVariable UUID contentId) {
		return publishingService.publish(contentId);
	}

	/** Yayımlanmış içeriği öne çıkarır; yalnız ADMIN. Zaten öne çıkarılmışsa etkisizdir. */
	@PutMapping("/featured")
	public ContentResponse feature(@PathVariable UUID contentId) {
		return publishingService.feature(contentId);
	}

	/** Öne çıkarmayı kaldırır; yalnız ADMIN. Öne çıkarılmamışsa etkisizdir. */
	@DeleteMapping("/featured")
	public ContentResponse unfeature(@PathVariable UUID contentId) {
		return publishingService.unfeature(contentId);
	}
}
