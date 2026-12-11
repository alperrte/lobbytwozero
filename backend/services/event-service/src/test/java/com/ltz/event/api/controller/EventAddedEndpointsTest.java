package com.ltz.event.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.ltz.event.api.dto.request.CalendarRequest;
import com.ltz.event.api.dto.request.PageQuery;
import com.ltz.event.api.dto.request.PollRequest;
import com.ltz.event.api.dto.request.UpdateEventRequest;
import com.ltz.event.api.dto.response.EventResponse;
import com.ltz.event.api.dto.response.MyParticipationPageResponse;
import com.ltz.event.api.dto.response.ParticipantPageResponse;
import com.ltz.event.api.dto.response.PollResponse;
import com.ltz.event.application.service.EventManagementService;
import com.ltz.event.application.service.EventService;
import com.ltz.event.application.service.ParticipationQueryService;
import com.ltz.event.application.service.PollService;
import com.ltz.event.domain.enums.EventStatus;
import com.ltz.event.domain.enums.EventType;
import com.ltz.event.domain.enums.HistoryState;
import com.ltz.event.domain.exception.EventActionForbiddenException;
import com.ltz.event.domain.exception.EventRuleViolationException;
import com.ltz.event.domain.exception.EventStateConflictException;
import com.ltz.event.domain.exception.ParticipationConflictException;
import com.ltz.event.domain.exception.PollNotFoundException;
import com.ltz.event.infrastructure.security.ProblemDetailSecurityHandler;
import com.ltz.event.infrastructure.security.SecurityConfig;

/** Eklenen uçların HTTP sözleşmesi ve katılım reddindeki {@code code} alanı (servisler taklit edilir). */
@WebMvcTest(controllers = { EventController.class, EventManagementController.class, ParticipationController.class,
		PollController.class })
@Import({ SecurityConfig.class, ProblemDetailSecurityHandler.class })
class EventAddedEndpointsTest {

	private static final UUID USER_ID = UUID.fromString("0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66");
	private static final UUID GAME_ID = UUID.fromString("0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66");
	private static final UUID EVENT_ID = UUID.fromString("0198a3c2-eeee-7d44-9a55-3f1c2b4d5e66");
	private static final String URL = "/api/v1/event/events";
	private static final String ONE = URL + "/" + EVENT_ID;
	private static final String UPDATE_BODY = """
			{"title":"Yeni","description":"D","startsAt":"2099-12-05T18:00:00Z","endsAt":"2099-12-05T21:00:00Z"}
			""";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private EventService eventService;

	@MockitoBean
	private EventManagementService managementService;

	@MockitoBean
	private ParticipationQueryService participationQueryService;

	@MockitoBean
	private PollService pollService;

	private static RequestPostProcessor player() {
		return jwt().jwt(token -> token.subject(USER_ID.toString()))
				.authorities(new SimpleGrantedAuthority("ROLE_PLAYER"));
	}

	private static EventResponse response() {
		Instant at = Instant.parse("2026-11-09T10:00:00Z");
		return new EventResponse(EVENT_ID, USER_ID, EventType.COMMUNITY, null, List.of(), "Yeni", "D",
				Instant.parse("2099-12-05T18:00:00Z"), Instant.parse("2099-12-05T21:00:00Z"), EventStatus.PLANNED, at, at,
				null, 0, null, null, false);
	}

	private static MockHttpServletRequestBuilder withJson(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	@Test
	void everyAddedEndpointRequiresAuthentication() throws Exception {
		for (MockHttpServletRequestBuilder request : List.of(get(URL + "/calendar"),
				withJson(put(ONE), UPDATE_BODY), post(ONE + "/cancel"), get(ONE + "/participants"),
				get("/api/v1/event/me/participations"), get(ONE + "/poll"), withJson(put(ONE + "/poll"), "{}"),
				withJson(put(ONE + "/poll/vote"), "{}"))) {
			mockMvc.perform(request).andExpect(status().isUnauthorized());
		}
		verifyNoInteractions(eventService, managementService, participationQueryService, pollService);
	}

	@Test
	void aRejectedRegistrationCarriesTheSameValueInReasonAndCode() throws Exception {
		when(eventService.joinEvent(EVENT_ID))
				.thenThrow(new ParticipationConflictException(ParticipationConflictException.Reason.ALREADY_JOINED));

		mockMvc.perform(post(ONE + "/participations").with(player())).andExpect(status().isConflict())
				.andExpect(jsonPath("$.reason").value("ALREADY_JOINED"))
				.andExpect(jsonPath("$.code").value("ALREADY_JOINED"));
	}

	@Test
	void updateAndCancelReachTheManagementService() throws Exception {
		when(managementService.updateEvent(eq(EVENT_ID), any(UpdateEventRequest.class))).thenReturn(response());
		when(managementService.cancelEvent(EVENT_ID)).thenReturn(response());

		mockMvc.perform(withJson(put(ONE).with(player()), UPDATE_BODY)).andExpect(status().isOk());
		mockMvc.perform(post(ONE + "/cancel").with(player())).andExpect(status().isOk());
	}

	@Test
	void anUpdateCannotChangeTypeOwnerOrStatus() throws Exception {
		for (String extra : List.of("\"type\":\"POLL\",", "\"organizerId\":\"" + USER_ID + "\",",
				"\"status\":\"CANCELLED\",")) {
			mockMvc.perform(withJson(put(ONE).with(player()), "{" + extra + UPDATE_BODY.substring(1)))
					.andExpect(status().isBadRequest());
		}
		verifyNoInteractions(managementService);
	}

	@Test
	void managementErrorsAreMappedWithStableCodes() throws Exception {
		when(managementService.cancelEvent(EVENT_ID))
				.thenThrow(new EventStateConflictException(EventStateConflictException.Reason.EVENT_ENDED))
				.thenThrow(EventActionForbiddenException.notOrganizer());

		mockMvc.perform(post(ONE + "/cancel").with(player())).andExpect(status().isConflict())
				.andExpect(jsonPath("$.reason").value("EVENT_ENDED"))
				.andExpect(jsonPath("$.code").value("EVENT_ENDED"));
		mockMvc.perform(post(ONE + "/cancel").with(player())).andExpect(status().isForbidden());
	}

	@Test
	void theCalendarNeedsABoundedRange() throws Exception {
		String[][] invalid = { { "2099-12-05T00:00:00Z", "2099-12-05T00:00:00Z" },
				{ "2099-12-06T00:00:00Z", "2099-12-05T00:00:00Z" },
				{ "2099-01-01T00:00:00Z", "2099-03-05T00:00:00Z" } };
		for (String[] range : invalid) {
			mockMvc.perform(get(URL + "/calendar").param("from", range[0]).param("to", range[1]).with(player()))
					.andExpect(status().isBadRequest());
		}
		for (String only : List.of("from", "to")) {
			mockMvc.perform(get(URL + "/calendar").param(only, "2099-12-05T00:00:00Z").with(player()))
					.andExpect(status().isBadRequest());
		}
		verifyNoInteractions(eventService);
		when(eventService.calendar(any(CalendarRequest.class)))
				.thenThrow(new EventRuleViolationException(EventRuleViolationException.Code.CALENDAR_TOO_BUSY));

		mockMvc.perform(get(URL + "/calendar").param("from", "2099-12-01T00:00:00Z").param("to", "2100-01-01T00:00:00Z")
				.with(player())).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CALENDAR_TOO_BUSY"));
	}

	@Test
	void participantAndHistoryEndpointsBindTheirParametersAndAreNotCacheable() throws Exception {
		when(participationQueryService.participants(eq(EVENT_ID), any(PageQuery.class)))
				.thenReturn(new ParticipantPageResponse(List.of(), 0, 20, 0, 0, false));
		when(participationQueryService.myParticipations(eq(HistoryState.COMPLETED), any(PageQuery.class)))
				.thenReturn(new MyParticipationPageResponse(List.of(), 0, 20, 0, 0, false));

		for (MockHttpServletRequestBuilder request : List.of(get(ONE + "/participants"),
				get("/api/v1/event/me/participations").param("eventState", "COMPLETED"))) {
			mockMvc.perform(request.with(player())).andExpect(status().isOk())
					.andExpect(header().string("Cache-Control", "no-store, private"));
		}
		mockMvc.perform(get("/api/v1/event/me/participations").param("eventState", "ATTENDED").with(player()))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get(ONE + "/participants").param("size", "51").with(player())).andExpect(status().isBadRequest());
	}

	@Test
	void pollEndpointsReachTheService() throws Exception {
		PollResponse poll = new PollResponse(EVENT_ID, "Soru", List.of(new PollResponse.Option(GAME_ID, "A")), null, true,
				null);
		when(pollService.getPoll(EVENT_ID)).thenReturn(poll).thenThrow(new PollNotFoundException());
		when(pollService.savePoll(eq(EVENT_ID), any(PollRequest.class))).thenReturn(poll);
		when(pollService.vote(EVENT_ID, GAME_ID)).thenReturn(poll);

		mockMvc.perform(get(ONE + "/poll").with(player())).andExpect(status().isOk())
				.andExpect(jsonPath("$.results").doesNotExist());
		mockMvc.perform(withJson(put(ONE + "/poll").with(player()), "{\"question\":\"Soru\",\"options\":[\"A\",\"B\"]}"))
				.andExpect(status().isOk());
		mockMvc.perform(withJson(put(ONE + "/poll/vote").with(player()), "{\"optionId\":\"" + GAME_ID + "\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(get(ONE + "/poll").with(player())).andExpect(status().isNotFound());
	}

	@Test
	void invalidPollBodiesAreRejected() throws Exception {
		String eleven = "\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\",\"9\",\"10\",\"11\"";
		for (String body : List.of("{\"question\":\"Soru\",\"options\":[\"A\"]}",
				"{\"question\":\"Soru\",\"options\":[" + eleven + "]}",
				"{\"question\":\"  \",\"options\":[\"A\",\"B\"]}", "{\"question\":\"Soru\",\"options\":[\"A\",\" \"]}",
				"{\"question\":\"Soru\",\"options\":[\"A\",\"" + "b".repeat(101) + "\"]}",
				"{\"question\":\"" + "s".repeat(201) + "\",\"options\":[\"A\",\"B\"]}", "{\"question\":\"Soru\"}")) {
			mockMvc.perform(withJson(put(ONE + "/poll").with(player()), body)).andExpect(status().isBadRequest());
		}
		mockMvc.perform(withJson(put(ONE + "/poll/vote").with(player()), "{}")).andExpect(status().isBadRequest());
		verifyNoInteractions(pollService);
	}
}
