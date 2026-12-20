package com.ltz.content.api.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.ManagedContentRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.api.dto.response.ManagedContentPageResponse;
import com.ltz.content.application.service.ManagedContentService;
import com.ltz.content.domain.enums.ContentType;

import jakarta.validation.Valid;

/** Kendi içeriklerim ve (yöneticiye) resmî duyurular (CONT-08). Yanıt kişiye özeldir, önbelleğe alınmaz. */
@RestController
@RequestMapping("/api/v1/content/me/contents")
public class ManagedContentController {

	private final ManagedContentService managedContentService;

	public ManagedContentController(ManagedContentService managedContentService) {
		this.managedContentService = managedContentService;
	}

	@GetMapping
	public ResponseEntity<ManagedContentPageResponse> list(@Valid ManagedContentRequest request) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
				.body(managedContentService.list(request));
	}

	/** En son kaydedilmiş taslak (varsayılan tür NEWS); taslak yoksa 204. Haber Paylaş ekranı açılırken çağrılır. */
	@GetMapping("/latest-draft")
	public ResponseEntity<ContentResponse> latestDraft(@RequestParam(defaultValue = "NEWS") ContentType type) {
		return managedContentService.latestDraft(type)
				.map(draft -> ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(draft))
				.orElseGet(() -> ResponseEntity.noContent().cacheControl(CacheControl.noStore().cachePrivate()).build());
	}
}
