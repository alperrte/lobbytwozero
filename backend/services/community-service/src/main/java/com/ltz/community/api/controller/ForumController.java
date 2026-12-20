package com.ltz.community.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.community.api.dto.request.CreateForumRequest;
import com.ltz.community.api.dto.request.ForumListRequest;
import com.ltz.community.api.dto.request.UpdateForumRequest;
import com.ltz.community.api.dto.response.ForumFollowResponse;
import com.ltz.community.api.dto.response.ForumPageResponse;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.service.ForumFollowService;
import com.ltz.community.application.service.ForumService;

import jakarta.validation.Valid;

/**
 * Oyun forumu uçları (COM-19). Liste ve detay misafire açıktır; forum oluşturma/güncelleme moderatör ya da yönetici rolü
 * ister; takip uçları kimlik ister. Yetki ve iş kuralları {@link ForumService} ve {@link ForumFollowService}'tedir.
 */
@RestController
@RequestMapping("/api/v1/community/forums")
public class ForumController {

	private final ForumService forumService;
	private final ForumFollowService followService;

	public ForumController(ForumService forumService, ForumFollowService followService) {
		this.forumService = forumService;
		this.followService = followService;
	}

	/** Görünür forumları keyset sayfalar; oyun, arama ve takip filtreleri isteğe bağlıdır. */
	@GetMapping
	public ForumPageResponse listForums(@Valid ForumListRequest request) {
		return forumService.listForums(request);
	}

	/** Forum detayı; gizli forum yalnız moderatöre görünür. */
	@GetMapping("/{forumId}")
	public ForumResponse getForum(@PathVariable UUID forumId) {
		return forumService.getForum(forumId);
	}

	/** Oyuna bağlı yeni forum açar (moderatör/yönetici); 201 döner. */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ForumResponse createForum(@Valid @RequestBody CreateForumRequest request) {
		return forumService.createForum(request);
	}

	/** Forumun başlık, açıklama ya da durumunu günceller (moderatör/yönetici). */
	@PatchMapping("/{forumId}")
	public ForumResponse updateForum(@PathVariable UUID forumId, @Valid @RequestBody UpdateForumRequest request) {
		return forumService.updateForum(forumId, request);
	}

	/** Forumu takip eder (idempotent). */
	@PutMapping("/{forumId}/follow")
	public ForumFollowResponse follow(@PathVariable UUID forumId) {
		return followService.follow(forumId);
	}

	/** Forum takibini bırakır (idempotent). */
	@DeleteMapping("/{forumId}/follow")
	public ForumFollowResponse unfollow(@PathVariable UUID forumId) {
		return followService.unfollow(forumId);
	}
}
