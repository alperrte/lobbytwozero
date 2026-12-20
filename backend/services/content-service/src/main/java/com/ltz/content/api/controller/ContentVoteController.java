package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.VoteRequest;
import com.ltz.content.api.dto.response.VoteStateResponse;
import com.ltz.content.application.service.ContentVoteService;

import jakarta.validation.Valid;

/** Habere yukarı/aşağı oy (oturum ister; yalnız yayımlanmış içerik). Sözleşme Community gönderi oyuyla aynıdır. */
@RestController
@RequestMapping("/api/v1/content/contents/{contentId}/vote")
public class ContentVoteController {

	private final ContentVoteService voteService;

	public ContentVoteController(ContentVoteService voteService) {
		this.voteService = voteService;
	}

	/** Oy verir ya da değiştirir. Oturum ister; yalnız yayımlanmış içerikte, kişi başına tek oy. */
	@PutMapping
	public VoteStateResponse vote(@PathVariable UUID contentId, @Valid @RequestBody VoteRequest request) {
		return voteService.vote(contentId, request.vote());
	}

	/** Oyu geri alır; oy yoksa etkisizdir. */
	@DeleteMapping
	public VoteStateResponse removeVote(@PathVariable UUID contentId) {
		return voteService.removeVote(contentId);
	}
}
