package com.ltz.content.api.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.content.api.dto.request.CreateReportRequest;
import com.ltz.content.api.dto.response.ReportResponse;
import com.ltz.content.application.service.ContentReportService;

import jakarta.validation.Valid;

/** Haber ve haber yorumu raporlama (giriş yapmış kullanıcı; karar admin-service moderasyon kuyruğunda verilir). */
@RestController
@RequestMapping("/api/v1/content/contents/{contentId}")
public class ContentReportController {

	private final ContentReportService reportService;

	public ContentReportController(ContentReportService reportService) {
		this.reportService = reportService;
	}

	@PostMapping("/reports")
	@ResponseStatus(HttpStatus.CREATED)
	public ReportResponse reportContent(@PathVariable UUID contentId, @Valid @RequestBody CreateReportRequest request) {
		return reportService.reportContent(contentId, request);
	}

	@PostMapping("/comments/{commentId}/reports")
	@ResponseStatus(HttpStatus.CREATED)
	public ReportResponse reportComment(@PathVariable UUID contentId, @PathVariable UUID commentId,
			@Valid @RequestBody CreateReportRequest request) {
		return reportService.reportComment(contentId, commentId, request);
	}
}
