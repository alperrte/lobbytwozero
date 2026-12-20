package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.CommentPageRequest;
import com.ltz.content.api.dto.request.CreateCommentRequest;
import com.ltz.content.api.dto.response.CommentPageResponse;
import com.ltz.content.api.dto.response.CommentResponse;
import com.ltz.content.application.service.ContentCommentService;

import jakarta.validation.Valid;

/** Haber yorumları: okuma herkese açık (yayımlanmış içerik), yazma ve silme oturum ister. */
@RestController
@RequestMapping("/api/v1/content/contents/{contentId}/comments")
public class ContentCommentController {

	private final ContentCommentService commentService;

	public ContentCommentController(ContentCommentService commentService) {
		this.commentService = commentService;
	}

	/** Yorumları eskiden yeniye sayfalar. Herkese açık; yalnız yayımlanmış (ya da çağıranın görebildiği) içerikte. */
	@GetMapping
	public CommentPageResponse list(@PathVariable UUID contentId, @Valid CommentPageRequest request) {
		return commentService.list(contentId, request);
	}

	/** Yorum ya da yanıt yazar (201). Oturum ister; yalnız yayımlanmış içerikte, yazar token'dan alınır. */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public CommentResponse create(@PathVariable UUID contentId, @Valid @RequestBody CreateCommentRequest request) {
		return commentService.create(contentId, request);
	}

	/** Yorumu siler (204): yazarı siler, moderatör ve yönetici kaldırır; başkası için 403. */
	@DeleteMapping("/{commentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable UUID contentId, @PathVariable UUID commentId) {
		commentService.delete(contentId, commentId);
	}
}
