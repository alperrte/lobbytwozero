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

import com.ltz.community.api.dto.request.CreatePostRequest;
import com.ltz.community.api.dto.request.LinkGameRequest;
import com.ltz.community.api.dto.request.PostFeedRequest;
import com.ltz.community.api.dto.request.UpdatePostRequest;
import com.ltz.community.api.dto.response.PostPageResponse;
import com.ltz.community.api.dto.response.PostResponse;
import com.ltz.community.api.dto.response.PostViewResponse;
import com.ltz.community.application.service.PostFeedService;
import com.ltz.community.application.service.PostService;

import jakarta.validation.Valid;

/**
 * Gönderi uçları: akış, detay, oluşturma, düzenleme, silme ve oyun bağlantısı. Okuma uçları misafire açıktır; yazma uçları
 * kimlik ister ve sahiplik denetimi servis katmanındadır ({@link PostService}, {@link PostFeedService}).
 */
@RestController
@RequestMapping("/api/v1/community/posts")
public class PostController {

	private final PostService postService;
	private final PostFeedService postFeedService;

	public PostController(PostService postService, PostFeedService postFeedService) {
		this.postService = postService;
		this.postFeedService = postFeedService;
	}

	/** Herkese açık gönderi akışı; arama, filtre, çoklu sıralama ve keyset sayfalama destekler. */
	@GetMapping
	public PostPageResponse listPosts(@Valid PostFeedRequest request) {
		return postFeedService.listPosts(request);
	}

	/** Gönderi detayı (sayaçlar, görseller, repost kaynağı ve çağıranın oyu ile). */
	@GetMapping("/{postId}")
	public PostViewResponse getPost(@PathVariable UUID postId) {
		return postFeedService.getPost(postId);
	}

	/** Sıradan gönderi, forum konusu ya da oyuna bağlı türlü içerik oluşturur; 201 döner. */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public PostResponse createPost(@Valid @RequestBody CreatePostRequest request) {
		return postService.createPost(request);
	}

	/** Gönderiyi bir oyuna bağlar ya da bağlı oyunu değiştirir. */
	@PutMapping("/{postId}/game")
	public PostResponse linkGame(@PathVariable UUID postId, @Valid @RequestBody LinkGameRequest request) {
		return postService.linkGame(postId, request);
	}

	/** Gönderinin oyun bağlantısını kaldırır; başarıda 204. */
	@DeleteMapping("/{postId}/game")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void unlinkGame(@PathVariable UUID postId) {
		postService.unlinkGame(postId);
	}

	/** Gönderiyi soft delete ile siler (görselleri de silinir); başarıda 204. */
	@DeleteMapping("/{postId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deletePost(@PathVariable UUID postId) {
		postService.deletePost(postId);
	}

	/** Gönderi gövdesini (ve isteğe bağlı kategori/başlığı) düzenler. */
	@PatchMapping("/{postId}")
	public PostResponse updatePost(@PathVariable UUID postId, @Valid @RequestBody UpdatePostRequest request) {
		return postService.updatePost(postId, request);
	}
}
