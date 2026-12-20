package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.ContentFeedRequest;
import com.ltz.content.api.dto.request.CreateContentRequest;
import com.ltz.content.api.dto.request.UpdateContentRequest;
import com.ltz.content.api.dto.response.ContentPageResponse;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.service.ContentFeedService;
import com.ltz.content.application.service.ContentService;

import jakarta.validation.Valid;

/**
 * İçerik akışı, detay ve yazar işlemleri (CONT-02/05/06/07). Controller yalnız istek doğrulaması ve yönlendirme yapar; kimlik,
 * sahiplik (IDOR) ve rol denetimleri servis katmanındadır ({@code ContentAccess}). Okuma uçları {@code SecurityConfig}'te
 * herkese açıktır; yazma uçları oturum ister ve {@code WriteRateLimitInterceptor} sınırına tabidir.
 */
@RestController
@RequestMapping("/api/v1/content/contents")
public class ContentController {

	private final ContentService contentService;
	private final ContentFeedService feedService;

	public ContentController(ContentService contentService, ContentFeedService feedService) {
		this.contentService = contentService;
		this.feedService = feedService;
	}

	/** Herkese açık akış: yalnız yayımlanmış içerik (arama, filtre, sayfalama). */
	@GetMapping
	public ContentPageResponse listContents(@Valid ContentFeedRequest request) {
		return feedService.list(request);
	}

	/**
	 * Yeni taslak oluşturur (201). Oturum ister; yazar token'dan alınır, durum her zaman {@code DRAFT}'tır. Resmî duyuru
	 * yalnız yöneticiye açıktır. Saatlik oluşturma ve taslak kotası serviste denetlenir.
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ContentResponse createDraft(@Valid @RequestBody CreateContentRequest request) {
		return contentService.createDraft(request);
	}

	/** Yayımlanmış içerik herkese açık; taslak yalnız sahibine görünür. {@code locale}: tr | en (çeviri yoksa ilk dil). */
	@GetMapping("/{contentId}")
	public ContentResponse getContent(@PathVariable UUID contentId,
			@RequestParam(required = false) String locale) {
		return contentService.getContent(contentId, locale);
	}

	/** İlk dildeki metni kısmen günceller. Yalnız sahibi (resmî duyuruda yönetici) ve yalnız taslak/yayımlanmış içerikte. */
	@PatchMapping("/{contentId}")
	public ContentResponse updateContent(@PathVariable UUID contentId, @Valid @RequestBody UpdateContentRequest request) {
		return contentService.updateContent(contentId, request);
	}

	/** İçeriği siler (204): silme işareti konur, metin, görsel, kategori, kaynak, yorum ve oylar kalıcı silinir. Yalnız sahibi. */
	@DeleteMapping("/{contentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteContent(@PathVariable UUID contentId) {
		contentService.deleteContent(contentId);
	}
}
