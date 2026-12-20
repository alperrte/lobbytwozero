package com.ltz.event.api.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ltz.event.api.dto.request.UpdateEventRequest;
import com.ltz.event.api.dto.response.EventResponse;
import com.ltz.event.application.service.EventManagementService;

import jakarta.validation.Valid;

/** Organizatörün güncelleme (EVT-14) ve iptal (EVT-15) uçları. Kullanıcı her zaman doğrulanmış token'dan alınır. */
@RestController
@RequestMapping(EventController.BASE_PATH + "/{eventId}")
public class EventManagementController {

	private final EventManagementService managementService;

	public EventManagementController(EventManagementService managementService) {
		this.managementService = managementService;
	}

	/** Sahiplik ve başlangıç zamanı denetiminden sonra düzenlenen etkinliği döner. */
	@PutMapping
	public EventResponse updateEvent(@PathVariable UUID eventId, @Valid @RequestBody UpdateEventRequest request) {
		return managementService.updateEvent(eventId, request);
	}

	/** Düzenleyicinin iptal isteğini işler. Tekrarlanan istekte de son durumu döner. */
	@PostMapping("/cancel")
	public EventResponse cancelEvent(@PathVariable UUID eventId) {
		return managementService.cancelEvent(eventId);
	}
}
