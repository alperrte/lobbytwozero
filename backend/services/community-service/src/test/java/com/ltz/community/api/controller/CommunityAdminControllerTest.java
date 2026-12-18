package com.ltz.community.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ltz.community.api.dto.request.AdminReportQueueRequest;
import com.ltz.community.api.dto.request.ModerationActionRequest;
import com.ltz.community.api.dto.response.AdminForumPageResponse;
import com.ltz.community.api.dto.response.AdminModerationEntryResponse;
import com.ltz.community.api.dto.response.AdminReportGroupResponse;
import com.ltz.community.api.dto.response.AdminReportQueueResponse;
import com.ltz.community.api.dto.response.AdminReportResponse;
import com.ltz.community.api.dto.response.AdminTargetResponse;
import com.ltz.community.api.dto.response.ForumResponse;
import com.ltz.community.application.service.CommunityAdminService;
import com.ltz.community.domain.enums.ForumStatus;
import com.ltz.community.domain.enums.ModerationAction;
import com.ltz.community.domain.enums.ReportReason;
import com.ltz.community.domain.enums.ReportStatus;
import com.ltz.community.domain.enums.ReportTarget;
import com.ltz.community.domain.exception.ModerationNotApplicableException;
import com.ltz.community.domain.exception.ModeratorRequiredException;
import com.ltz.community.infrastructure.security.ProblemDetailSecurityHandler;
import com.ltz.community.infrastructure.security.SecurityConfig;

@WebMvcTest(CommunityAdminController.class)
@Import({ SecurityConfig.class, ProblemDetailSecurityHandler.class })
class CommunityAdminControllerTest {

	private static final UUID USER_ID = UUID.fromString("0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66");
	private static final UUID POST_ID = UUID.fromString("0198a3c2-9999-7d44-9a55-3f1c2b4d5e66");
	private static final UUID FORUM_ID = UUID.fromString("0198a3c2-bbbb-7d44-9a55-3f1c2b4d5e66");
	private static final Instant AT = Instant.parse("2026-10-21T10:00:00Z");
	private static final String BASE = "/api/v1/community/admin";
	private static final String TARGET = BASE + "/targets/POST/" + POST_ID;
	private static final String HIDE = "{\"action\":\"HIDE\",\"reason\":\"spam\"}";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CommunityAdminService adminService;

	private static AdminTargetResponse target(String status) {
		return new AdminTargetResponse(ReportTarget.POST, POST_ID, POST_ID, null, USER_ID, status, null, "metin", AT, AT,
				List.of(new AdminReportResponse(UUID.randomUUID(), ReportReason.SPAM, "ayrıntı", ReportStatus.OPEN, AT)),
				List.of(new AdminModerationEntryResponse(ModerationAction.HIDE, "spam", AT)));
	}

	@Test
	void moderatorReadsTheQueueWithoutCachingAndWithoutReporterIds() throws Exception {
		when(adminService.reportQueue(any())).thenReturn(new AdminReportQueueResponse(List.of(
				new AdminReportGroupResponse(ReportTarget.POST, POST_ID, POST_ID, USER_ID, "VISIBLE", "önizleme", 2,
						Map.of(ReportReason.SPAM, 2L), AT, AT)), 0, false));

		mockMvc.perform(get(BASE + "/reports").param("status", "OPEN").param("targetType", "POST").param("size", "10")
				.with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-store, private"))
				.andExpect(jsonPath("$.items[0].reportCount").value(2))
				.andExpect(jsonPath("$.items[0].reasons.SPAM").value(2))
				.andExpect(jsonPath("$.items[0].reporterId").doesNotExist());

		ArgumentCaptor<AdminReportQueueRequest> captured = ArgumentCaptor.forClass(AdminReportQueueRequest.class);
		verify(adminService).reportQueue(captured.capture());
		assertThat(captured.getValue().targetType()).isEqualTo(ReportTarget.POST);
		assertThat(captured.getValue().size()).isEqualTo(10);
	}

	@Test
	void moderatorViewsAndModeratesATarget() throws Exception {
		when(adminService.target(ReportTarget.POST, POST_ID)).thenReturn(target("VISIBLE"));
		when(adminService.moderate(eq(ReportTarget.POST), eq(POST_ID), any())).thenReturn(target("HIDDEN"));

		mockMvc.perform(get(TARGET).with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.reports[0].reason").value("SPAM"))
				.andExpect(jsonPath("$.history[0].actorId").doesNotExist());
		mockMvc.perform(post(TARGET + "/actions").with(jwt().jwt(token -> token.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON).content(HIDE))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-store, private"))
				.andExpect(jsonPath("$.status").value("HIDDEN"));

		ArgumentCaptor<ModerationActionRequest> captured = ArgumentCaptor.forClass(ModerationActionRequest.class);
		verify(adminService).moderate(eq(ReportTarget.POST), eq(POST_ID), captured.capture());
		assertThat(captured.getValue().action()).isEqualTo(ModerationAction.HIDE);
	}

	@Test
	void moderatorListsAndHidesForums() throws Exception {
		ForumResponse forum = new ForumResponse(FORUM_ID, null, "genel", "Genel", null, ForumStatus.HIDDEN, AT, AT, 0L, false);
		when(adminService.forums(any())).thenReturn(new AdminForumPageResponse(List.of(forum), 0, false));
		when(adminService.moderateForum(eq(FORUM_ID), any())).thenReturn(forum);

		mockMvc.perform(get(BASE + "/forums").param("status", "HIDDEN")
				.with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].status").value("HIDDEN"));
		mockMvc.perform(post(BASE + "/forums/" + FORUM_ID + "/actions")
				.with(jwt().jwt(token -> token.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON).content(HIDE))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("HIDDEN"));
	}

	@Test
	void anonymousCallersAreRejectedBeforeTheService() throws Exception {
		mockMvc.perform(get(BASE + "/reports")).andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		mockMvc.perform(get(TARGET)).andExpect(status().isUnauthorized());
		mockMvc.perform(post(TARGET + "/actions").contentType(MediaType.APPLICATION_JSON).content(HIDE))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get(BASE + "/forums")).andExpect(status().isUnauthorized());
		verifyNoInteractions(adminService);
	}

	@Test
	void nonModeratorsGetForbiddenAndStateConflictsAreConflicts() throws Exception {
		when(adminService.reportQueue(any())).thenThrow(new ModeratorRequiredException());
		mockMvc.perform(get(BASE + "/reports").with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isForbidden())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

		when(adminService.moderate(eq(ReportTarget.POST), eq(POST_ID), any()))
				.thenThrow(new ModerationNotApplicableException());
		mockMvc.perform(post(TARGET + "/actions").with(jwt().jwt(token -> token.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON).content(HIDE))
				.andExpect(status().isConflict());
	}

	@Test
	void invalidInputIsRejectedBeforeTheService() throws Exception {
		String[] bodies = { "{\"action\":\"HIDE\"}", "{\"action\":\"HIDE\",\"reason\":\"   \"}",
				"{\"action\":\"HIDE\",\"reason\":\"" + "x".repeat(501) + "\"}", "{\"action\":\"hide\",\"reason\":\"spam\"}",
				"{\"action\":\"HIDE\",\"reason\":\"a\\u0000b\"}", "{\"reason\":\"spam\"}" };
		for (String body : bodies) {
			mockMvc.perform(post(TARGET + "/actions").with(jwt().jwt(token -> token.subject(USER_ID.toString())))
					.contentType(MediaType.APPLICATION_JSON).content(body))
					.andExpect(status().isBadRequest());
		}
		mockMvc.perform(get(BASE + "/targets/FORUM/" + POST_ID).with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get(BASE + "/targets/POST/not-a-uuid").with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get(BASE + "/reports").param("size", "51")
				.with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isBadRequest());
		mockMvc.perform(get(BASE + "/reports").param("status", "open")
				.with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(adminService);
	}
}
