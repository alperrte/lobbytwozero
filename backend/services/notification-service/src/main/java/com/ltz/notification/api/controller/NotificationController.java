package com.ltz.notification.api.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.notification.api.dto.request.NotificationPreferenceUpdateRequest;
import com.ltz.notification.api.dto.response.NotificationPageResponse;
import com.ltz.notification.api.dto.response.NotificationPreferenceResponse;
import com.ltz.notification.api.dto.response.UnreadCountResponse;
import com.ltz.notification.application.service.NotificationPreferenceService;
import com.ltz.notification.application.service.NotificationService;

import jakarta.validation.Valid;

/**
 * Giriş yapmış kullanıcının kendi bildirimleri ve tercihleri. Kimlik yalnız token'dan gelir; yolda veya gövdede
 * kullanıcı kimliği alınmaz.
 */
@RestController
@RequestMapping(NotificationController.BASE_PATH)
public class NotificationController {

	public static final String BASE_PATH = "/api/v1/notification";

	private final NotificationService notificationService;
	private final NotificationPreferenceService preferenceService;

	public NotificationController(NotificationService notificationService,
			NotificationPreferenceService preferenceService) {
		this.notificationService = notificationService;
		this.preferenceService = preferenceService;
	}

	@GetMapping("/notifications")
	public NotificationPageResponse list(@RequestParam(required = false) Integer limit,
			@RequestParam(required = false) String cursor) {
		return notificationService.list(limit, cursor);
	}

	@GetMapping("/notifications/unread-count")
	public UnreadCountResponse unreadCount() {
		return new UnreadCountResponse(notificationService.unreadCount());
	}

	@PostMapping("/notifications/{notificationId}/read")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void markRead(@PathVariable UUID notificationId) {
		notificationService.markRead(notificationId);
	}

	@PostMapping("/notifications/read-all")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void markAllRead() {
		notificationService.markAllRead();
	}

	@GetMapping("/preferences")
	public List<NotificationPreferenceResponse> preferences() {
		return preferenceService.list();
	}

	@PutMapping("/preferences/{type}")
	public NotificationPreferenceResponse updatePreference(@PathVariable String type,
			@Valid @RequestBody NotificationPreferenceUpdateRequest request) {
		return preferenceService.update(type, request.enabled());
	}
}
