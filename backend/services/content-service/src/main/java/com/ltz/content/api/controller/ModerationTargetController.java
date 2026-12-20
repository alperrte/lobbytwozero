package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.response.ModerationTargetResponse;
import com.ltz.content.application.service.ModerationTargetService;
import com.ltz.content.domain.enums.ReportTargetType;

/**
 * Admin moderasyon kuyruğunun hedef önizlemesi (yalnız MODERATOR / ADMIN; salt okunur). Karar bu serviste verilmez:
 * admin-service'in {@code ModerationActionTaken} olayıyla gelir.
 */
@RestController
@RequestMapping("/api/v1/content/moderation/targets")
public class ModerationTargetController {

	private final ModerationTargetService targetService;

	public ModerationTargetController(ModerationTargetService targetService) {
		this.targetService = targetService;
	}

	/** Raporlanan haber ya da yorumun önizlemesi. Yalnız MODERATOR/ADMIN (serviste denetlenir). */
	@GetMapping("/{targetType}/{targetId}")
	public ModerationTargetResponse target(@PathVariable ReportTargetType targetType, @PathVariable UUID targetId) {
		return targetService.target(targetType, targetId);
	}
}
