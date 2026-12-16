package com.ltz.admin.api.controller;

import java.util.UUID;

import com.ltz.admin.application.service.CommunityModeration;
import com.ltz.admin.application.service.CommunityModeration.Action;
import com.ltz.admin.application.service.CommunityModeration.Decision;
import com.ltz.admin.infrastructure.security.AdminModerationSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ModerationController.class)
@Import(AdminModerationSecurity.class)
class ModerationControllerTest {
    private static final String CASES = "/api/v1/admin/moderation/cases";
    private static final String ACTIONS = CASES + "/{id}/actions";

    @Autowired private MockMvc mvc;
    @MockitoBean private CommunityModeration moderation;

    @Test
    void playerCannotReadOrApplyReports() throws Exception {
        var player = jwt().authorities(new SimpleGrantedAuthority("ROLE_PLAYER"));
        mvc.perform(get(CASES).with(player)).andExpect(status().isForbidden());
        mvc.perform(post(ACTIONS, UUID.randomUUID()).with(player).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\",\"reason\":\"This report was reviewed.\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(moderation);
    }

    @Test
    void moderatorCreatesPendingActionUsingAuthenticatedActor() throws Exception {
        UUID actorId = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        var decision = new Decision(UUID.randomUUID(), "PENDING_APPLY");
        when(moderation.decide(caseId, actorId, "MODERATOR", Action.HIDE, "Reviewed the report")).thenReturn(decision);

        mvc.perform(post(ACTIONS, caseId).with(csrf()).with(jwt()
                        .jwt(token -> token.subject(actorId.toString()).claim("roles", java.util.List.of("MODERATOR")))
                        .authorities(new SimpleGrantedAuthority("ROLE_MODERATOR")))
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"HIDE\",\"reason\":\"Reviewed the report\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.id").value(decision.id().toString()));
        verify(moderation).decide(caseId, actorId, "MODERATOR", Action.HIDE, "Reviewed the report");
    }
}
