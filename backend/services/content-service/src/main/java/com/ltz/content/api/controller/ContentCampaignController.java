package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.CampaignRequest;
import com.ltz.content.api.dto.response.ContentResponse;
import com.ltz.content.application.service.ContentCampaignService;

import jakarta.validation.Valid;

/** Kampanya geçerliliği (FR-CONT-02); yalnız ADMIN. */
@RestController
@RequestMapping("/api/v1/content/contents/{contentId}/campaign")
public class ContentCampaignController {

	private final ContentCampaignService campaignService;

	public ContentCampaignController(ContentCampaignService campaignService) {
		this.campaignService = campaignService;
	}

	/** Kampanya geçerliliğini yazar ve {@code CAMPAIGN} kategorisini atar. Yalnız ADMIN (serviste denetlenir). */
	@PutMapping
	public ContentResponse schedule(@PathVariable UUID contentId, @Valid @RequestBody CampaignRequest request) {
		return campaignService.schedule(contentId, request);
	}

	/** Kampanyayı ve kategorisini kaldırır; kampanya değilse etkisizdir. Yalnız ADMIN. */
	@DeleteMapping
	public ContentResponse remove(@PathVariable UUID contentId) {
		return campaignService.remove(contentId);
	}
}
