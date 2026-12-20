package com.ltz.community.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.community.api.dto.request.CommentPageRequest;
import com.ltz.community.api.dto.request.CreateCommentRequest;
import com.ltz.community.api.dto.request.UpdateCommentRequest;
import com.ltz.community.api.dto.response.CommentPageResponse;
import com.ltz.community.api.dto.response.CommentResponse;
import com.ltz.community.application.service.CommentFeedService;
import com.ltz.community.application.service.CommentService;

import jakarta.validation.Valid;

/**
 * Yorum uçları (COM-07, COM-08, COM-09). Okuma uçları (liste, tek yorum, yanıtlar) misafire açıktır; yazma, düzenleme ve
 * silme kimlik ister. İş kuralları {@link CommentService} ve {@link CommentFeedService}'tedir.
 */
@RestController
@RequestMapping("/api/v1/community")
public class CommentController {

	private final CommentService commentService;
	private final CommentFeedService commentFeedService;

	public CommentController(CommentService commentService, CommentFeedService commentFeedService) {
		this.commentService = commentService;
		this.commentFeedService = commentFeedService;
	}

	/** Gönderiye yorum ya da (üst yorum verilmişse) yanıt yazar; 201 döner. */
	@PostMapping("/posts/{postId}/comments")
	@ResponseStatus(HttpStatus.CREATED)
	public CommentResponse createComment(@PathVariable UUID postId, @Valid @RequestBody CreateCommentRequest request) {
		return commentService.createComment(postId, request);
	}

	/** Gönderinin üst düzey yorumlarını eskiden yeniye keyset sayfalar. */
	@GetMapping("/posts/{postId}/comments")
	public CommentPageResponse listComments(@PathVariable UUID postId, @Valid CommentPageRequest request) {
		return commentFeedService.listComments(postId, request);
	}

	/** Tek yorum (bildirimden yoruma derin bağlantı). */
	@GetMapping("/comments/{commentId}")
	public CommentResponse getComment(@PathVariable UUID commentId) {
		return commentFeedService.getComment(commentId);
	}

	/** Bir yorumun doğrudan yanıtlarını eskiden yeniye keyset sayfalar. */
	@GetMapping("/comments/{commentId}/replies")
	public CommentPageResponse listReplies(@PathVariable UUID commentId, @Valid CommentPageRequest request) {
		return commentFeedService.listReplies(commentId, request);
	}

	/** Yorum gövdesini düzenler; yalnız yazarı düzenleyebilir. */
	@PatchMapping("/comments/{commentId}")
	public CommentResponse updateComment(@PathVariable UUID commentId,
			@Valid @RequestBody UpdateCommentRequest request) {
		return commentService.updateComment(commentId, request);
	}

	/** Yorumu soft delete ile siler; yalnız yazarı silebilir, başarıda 204. */
	@DeleteMapping("/comments/{commentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteComment(@PathVariable UUID commentId) {
		commentService.deleteComment(commentId);
	}
}
