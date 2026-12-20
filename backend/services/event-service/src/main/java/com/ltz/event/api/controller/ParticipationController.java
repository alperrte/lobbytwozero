package com.ltz.event.api.controller;

import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.event.api.dto.request.PageQuery;
import com.ltz.event.api.dto.response.MyParticipationPageResponse;
import com.ltz.event.api.dto.response.ParticipantPageResponse;
import com.ltz.event.application.service.ParticipationQueryService;
import com.ltz.event.domain.enums.HistoryState;

import jakarta.validation.Valid;

/**
 * Katılım okuma uçları: katılımcı listesi (EVT-12) ve kendi kayıt geçmişi (EVT-23). Katılma ve ayrılma uçları
 * {@link EventController} üzerindedir. Kullanıcı her zaman doğrulanmış token'dan alınır.
 */
@RestController
@RequestMapping(ParticipationController.BASE_PATH)
public class ParticipationController {

	public static final String BASE_PATH = "/api/v1/event";

	private final ParticipationQueryService queryService;

	public ParticipationController(ParticipationQueryService queryService) {
		this.queryService = queryService;
	}

	/** Görüntüleme yetkisi denetlenen etkinliğin katılımcılarını sayfalı döner. */
	@GetMapping("/events/{eventId}/participants")
	public ResponseEntity<ParticipantPageResponse> participants(@PathVariable UUID eventId, @Valid PageQuery page) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
				.body(queryService.participants(eventId, page));
	}

	/** Geçmiş filtresini yalnız oturum sahibinin katılımlarına uygular. */
	@GetMapping("/me/participations")
	public ResponseEntity<MyParticipationPageResponse> myParticipations(
			@RequestParam(name = "eventState", required = false) HistoryState eventState, @Valid PageQuery page) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
				.body(queryService.myParticipations(eventState, page));
	}
}
