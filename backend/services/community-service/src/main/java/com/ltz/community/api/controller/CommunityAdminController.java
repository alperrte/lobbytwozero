package com.ltz.community.api.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.community.api.dto.request.AdminForumListRequest;
import com.ltz.community.api.dto.request.AdminReportQueueRequest;
import com.ltz.community.api.dto.request.ModerationActionRequest;
import com.ltz.community.api.dto.response.AdminForumPageResponse;
import com.ltz.community.api.dto.response.AdminReportQueueResponse;
import com.ltz.community.api.dto.response.AdminTargetResponse;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.service.CommunityAdminService;
import com.ltz.community.domain.enums.ReportTarget;

/**
 * Ortak yönetim panelinin Community bölümü. Kimlik zorunludur; MODERATOR/ADMIN rolü servis katmanında her çağrıda
 * denetlenir (403). Yanıtlar moderasyon verisi taşıdığından önbelleğe alınmaz.
 */
@RestController
@RequestMapping("/api/v1/community/admin")
public class CommunityAdminController {

	private static final CacheControl NO_STORE = CacheControl.noStore().cachePrivate();

	private final CommunityAdminService adminService;

	public CommunityAdminController(CommunityAdminService adminService) {
		this.adminService = adminService;
	}

	@GetMapping("/reports")
	public ResponseEntity<AdminReportQueueResponse> reportQueue(@Valid AdminReportQueueRequest request) {
		return ResponseEntity.ok().cacheControl(NO_STORE).body(adminService.reportQueue(request));
	}

	@GetMapping("/targets/{targetType}/{targetId}")
	public ResponseEntity<AdminTargetResponse> target(@PathVariable ReportTarget targetType,
			@PathVariable UUID targetId) {
		return ResponseEntity.ok().cacheControl(NO_STORE).body(adminService.target(targetType, targetId));
	}

	@PostMapping("/targets/{targetType}/{targetId}/actions")
	public ResponseEntity<AdminTargetResponse> moderate(@PathVariable ReportTarget targetType,
			@PathVariable UUID targetId, @Valid @RequestBody ModerationActionRequest request) {
		return ResponseEntity.ok().cacheControl(NO_STORE).body(adminService.moderate(targetType, targetId, request));
	}

	@GetMapping("/forums")
	public ResponseEntity<AdminForumPageResponse> forums(@Valid AdminForumListRequest request) {
		return ResponseEntity.ok().cacheControl(NO_STORE).body(adminService.forums(request));
	}

	@PostMapping("/forums/{forumId}/actions")
	public ResponseEntity<ForumResponse> moderateForum(@PathVariable UUID forumId,
			@Valid @RequestBody ModerationActionRequest request) {
		return ResponseEntity.ok().cacheControl(NO_STORE).body(adminService.moderateForum(forumId, request));
	}
}
