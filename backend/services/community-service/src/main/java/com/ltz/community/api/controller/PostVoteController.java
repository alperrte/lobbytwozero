package com.ltz.community.api.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.community.api.dto.request.VoteRequest;
import com.ltz.community.api.dto.response.VoteStateResponse;
import com.ltz.community.application.service.PostLikeService;

/** Gönderi yukarı/aşağı oyu. Eski {@code /like} uçları geriye dönük uyumluluk için korunur (yukarı oy). */
@RestController
@RequestMapping("/api/v1/community/posts/{postId}/vote")
public class PostVoteController {

	private final PostLikeService postLikeService;

	public PostVoteController(PostLikeService postLikeService) {
		this.postLikeService = postLikeService;
	}

	/** Yukarı ya da aşağı oy verir; ters oy varsa çevirir (idempotent). */
	@PutMapping
	public VoteStateResponse vote(@PathVariable UUID postId, @Valid @RequestBody VoteRequest request) {
		return postLikeService.vote(postId, request.vote());
	}

	/** Çağıranın oyunu yönü ne olursa olsun kaldırır. */
	@DeleteMapping
	public VoteStateResponse removeVote(@PathVariable UUID postId) {
		return postLikeService.removeVote(postId);
	}
}
