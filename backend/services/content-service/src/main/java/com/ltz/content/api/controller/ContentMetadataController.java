package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.LinkGameRequest;
import com.ltz.content.api.dto.request.ReplaceCategoriesRequest;
import com.ltz.content.api.dto.request.ReplaceSourcesRequest;
import com.ltz.content.api.dto.request.PublicationDateRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.service.ContentMetadataService;

import jakarta.validation.Valid;

/**
 * İçerik üst verisi: kategoriler (CONT-03), kaynaklar (CONT-16) ve ilişkili oyun (CONT-01/13). Uçlar oturum ister; "sahibi"
 * içeriği yönetebilen kişidir (yazar, resmî duyuruda ayrıca ADMIN; {@code ContentAccess}) ve yalnız taslak ya da yayımlanmış
 * içerik değiştirilir.
 */
@RestController
@RequestMapping("/api/v1/content/contents/{contentId}")
public class ContentMetadataController {

	private final ContentMetadataService metadataService;

	public ContentMetadataController(ContentMetadataService metadataService) {
		this.metadataService = metadataService;
	}

	/** Kategorileri tamamen değiştirir. Yalnız sahibi; kampanya kategorisi bu uçla atanmaz. */
	@PutMapping("/categories")
	public ContentResponse replaceCategories(@PathVariable UUID contentId,
			@Valid @RequestBody ReplaceCategoriesRequest request) {
		return metadataService.replaceCategories(contentId, request);
	}

	/** Kaynakları tamamen değiştirir. Bağlantılar yalnız {@code https://} olabilir; sunucu bu adreslere istek atmaz. */
	@PutMapping("/sources")
	public ContentResponse replaceSources(@PathVariable UUID contentId, @Valid @RequestBody ReplaceSourcesRequest request) {
		return metadataService.replaceSources(contentId, request);
	}

	/** Kaynağın yayın tarihini yazar ({@code null} temizler). Yalnız sahibi. */
	@PutMapping("/publication-date")
	public ContentResponse replacePublicationDate(@PathVariable UUID contentId,
			@Valid @RequestBody PublicationDateRequest request) {
		return metadataService.replacePublicationDate(contentId, request);
	}

	/** İçeriği bir oyuna bağlar. Yalnız sahibi; oyun game-service'te doğrulanır (ulaşılamazsa 503). */
	@PutMapping("/game")
	public ContentResponse linkGame(@PathVariable UUID contentId, @Valid @RequestBody LinkGameRequest request) {
		return metadataService.linkGame(contentId, request.gameId());
	}

	/** Oyun ilişkisini kaldırır. Yalnız sahibi; ilişki yoksa etkisizdir. */
	@DeleteMapping("/game")
	public ContentResponse unlinkGame(@PathVariable UUID contentId) {
		return metadataService.unlinkGame(contentId);
	}
}
