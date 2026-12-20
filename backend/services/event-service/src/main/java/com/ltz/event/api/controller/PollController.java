package com.ltz.event.api.controller;

import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.event.api.dto.request.PollRequest;
import com.ltz.event.api.dto.request.PollVoteRequest;
import com.ltz.event.api.dto.response.PollResponse;
import com.ltz.event.application.service.PollService;

import jakarta.validation.Valid;

/** Topluluk oylaması uçları (EVT-20). Oylama ve oy PUT ile yazılır; tekrar istek güvenlidir. */
@RestController
@RequestMapping(PollController.BASE_PATH)
public class PollController {

	public static final String BASE_PATH = "/api/v1/event/events/{eventId}/poll";

	private final PollService pollService;

	public PollController(PollService pollService) {
		this.pollService = pollService;
	}

	/** İzleyicinin tercihini ve oylama bittiyse toplu sonuçları döner. */
	@GetMapping
	public ResponseEntity<PollResponse> getPoll(@PathVariable UUID eventId) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate()).body(pollService.getPoll(eventId));
	}

	/** Düzenleyicinin soru ve seçeneklerini etkinliğin oylaması olarak kaydeder. */
	@PutMapping
	public PollResponse savePoll(@PathVariable UUID eventId, @Valid @RequestBody PollRequest request) {
		return pollService.savePoll(eventId, request);
	}

	/** Seçeneği aktif oylamaya kaydeder ve çağıranın son tercihini döner. */
	@PutMapping("/vote")
	public PollResponse vote(@PathVariable UUID eventId, @Valid @RequestBody PollVoteRequest request) {
		return pollService.vote(eventId, request.optionId());
	}
}
