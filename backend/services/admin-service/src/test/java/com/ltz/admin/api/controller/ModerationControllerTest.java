package com.ltz.admin.api.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.ltz.admin.application.service.CommunityModeration;
import com.ltz.admin.application.service.CommunityModeration.Decision;
import com.ltz.admin.application.service.HardwareModerationSync;
import com.ltz.admin.domain.enums.Action;
import com.ltz.admin.domain.enums.EventOutcome;
import com.ltz.admin.domain.enums.ModerationSource;
import com.ltz.admin.domain.enums.TargetType;
import com.ltz.admin.infrastructure.security.AdminModerationSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
    private static final String EVENTS = "/internal/events";
    private static final Instant REPORTED_AT = Instant.parse("2026-12-16T12:00:00Z");

    @Autowired private MockMvc mvc;
    @MockitoBean private CommunityModeration moderation;
    @MockitoBean private HardwareModerationSync hardwareSync;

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

    @Test
    void adminCanListCases() throws Exception {
        when(moderation.cases(2)).thenReturn(List.of());

        mvc.perform(get(CASES).param("page", "2")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        verify(moderation).cases(2);
    }

    @Test
    void adminRestoreRecordsTheAdminRoleWhenTheTokenAlsoHasModerator() throws Exception {
        UUID actorId = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        var decision = new Decision(UUID.randomUUID(), "PENDING_APPLY");
        when(moderation.decide(caseId, actorId, "ADMIN", Action.RESTORE, "Reviewed the appeal")).thenReturn(decision);

        mvc.perform(post(ACTIONS, caseId).with(csrf()).with(jwt()
                        .jwt(token -> token.subject(actorId.toString()).claim("roles", List.of("MODERATOR", "ADMIN")))
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_MODERATOR")))
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"RESTORE\",\"reason\":\"Reviewed the appeal\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.id").value(decision.id().toString()));
        verify(moderation).decide(caseId, actorId, "ADMIN", Action.RESTORE, "Reviewed the appeal");
    }

    @Test
    void communityPostReportIsProcessedOnce() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(moderation.report(report.expected(ModerationSource.COMMUNITY, TargetType.POST))).thenReturn(true, false);

        mvc.perform(eventRequest("svc:community-service", report.body("community-service", "ContentReported", "POST")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("PROCESSED"));
        mvc.perform(eventRequest("svc:community-service", report.body("community-service", "ContentReported", "POST")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("DUPLICATE"));
    }

    @Test
    void communityCommentReportBecomesACommentCase() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(moderation.report(report.expected(ModerationSource.COMMUNITY, TargetType.COMMENT))).thenReturn(true);

        mvc.perform(eventRequest("svc:community-service", report.body("community-service", "ContentReported", "COMMENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("PROCESSED"));
        verify(moderation).report(report.expected(ModerationSource.COMMUNITY, TargetType.COMMENT));
    }

    @Test
    void moderatorCanDismissAReport() throws Exception {
        UUID actorId = UUID.randomUUID();
        UUID caseId = UUID.randomUUID();
        var decision = new Decision(UUID.randomUUID(), "PENDING_APPLY");
        when(moderation.decide(caseId, actorId, "MODERATOR", Action.DISMISS, "No rule was broken")).thenReturn(decision);

        mvc.perform(post(ACTIONS, caseId).with(csrf()).with(jwt()
                        .jwt(token -> token.subject(actorId.toString()).claim("roles", List.of("MODERATOR")))
                        .authorities(new SimpleGrantedAuthority("ROLE_MODERATOR")))
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"DISMISS\",\"reason\":\"No rule was broken\"}"))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.applyStatus").value("PENDING_APPLY"));
        verify(moderation).decide(caseId, actorId, "MODERATOR", Action.DISMISS, "No rule was broken");
    }

    @Test
    void rejectsForeignProducersAndUnsupportedEventsAndIgnoresUnknownTargets() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        mvc.perform(eventRequest("svc:foreign-service", report.body("community-service", "ContentReported", "POST")))
                .andExpect(status().isForbidden());
        mvc.perform(eventRequest("svc:community-service", report.body("foreign-service", "ContentReported", "POST")))
                .andExpect(status().isForbidden());
        mvc.perform(eventRequest("svc:community-service", report.body("community-service", "PostLiked", "POST")))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(eventRequest("svc:community-service", report.body("community-service", "ContentReported", "FORUM")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("IGNORED"));
        verifyNoInteractions(moderation);
    }

    @Test
    void hardwareReportsBecomeHardwareCases() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(moderation.report(report.expected(ModerationSource.HARDWARE, TargetType.DEAL_POST))).thenReturn(true);

        mvc.perform(eventRequest("svc:hardware-service", report.body("hardware-service", "ContentReported", "DEAL_POST")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("PROCESSED"));
        verify(moderation).report(report.expected(ModerationSource.HARDWARE, TargetType.DEAL_POST));
    }

    @Test
    void aProducerCannotActForAnotherServiceOrItsTargets() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        mvc.perform(eventRequest("svc:community-service", report.body("hardware-service", "ContentReported", "DEAL_POST")))
                .andExpect(status().isForbidden());
        mvc.perform(eventRequest("svc:hardware-service", report.body("community-service", "ContentReported", "POST")))
                .andExpect(status().isForbidden());
        mvc.perform(eventRequest("svc:hardware-service", report.body("hardware-service", "ContentReported", "POST")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("IGNORED"));
        mvc.perform(eventRequest("svc:community-service",
                        report.body("community-service", "ContentReported", "HARDWARE_REVIEW")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("IGNORED"));
        mvc.perform(eventRequest("svc:community-service",
                        decisionBody("community-service", UUID.randomUUID(), UUID.randomUUID(), "HIDE")))
                .andExpect(status().isUnprocessableContent());
        verifyNoInteractions(moderation, hardwareSync);
    }

    @Test
    void anAppliedHardwareDecisionIsForwardedToTheCaseSync() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID reviewId = UUID.randomUUID();
        var expected = new HardwareModerationSync.AppliedDecision(eventId, TargetType.HARDWARE_REVIEW, reviewId,
                Action.HIDE, REPORTED_AT);
        when(hardwareSync.apply(expected)).thenReturn(EventOutcome.PROCESSED);

        mvc.perform(eventRequest("svc:hardware-service", decisionBody("hardware-service", eventId, reviewId, "HIDE")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("PROCESSED"));
        mvc.perform(eventRequest("svc:hardware-service", decisionBody("hardware-service", eventId, reviewId, "DISMISS")))
                .andExpect(status().isBadRequest());
        verify(hardwareSync).apply(expected);
    }

    private static String decisionBody(String producer, UUID eventId, UUID targetId, String action) {
        return """
                {"eventId":"%s","eventType":"ModerationDecisionApplied","eventVersion":1,"occurredAt":"%s",
                "producer":"%s","aggregateId":"%s","payload":{"targetType":"HARDWARE_REVIEW","targetId":"%s",
                "action":"%s","decidedAt":"%s"}}
                """.formatted(eventId, REPORTED_AT, producer, targetId, targetId, action, REPORTED_AT);
    }

    @Test
    void contentNewsReportBecomesANewsCaseFromTheContentSourceOnce() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(moderation.report(report.expected(ModerationSource.CONTENT, TargetType.NEWS))).thenReturn(true, false);

        mvc.perform(eventRequest("svc:content-service", report.contentBody("NEWS", null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("PROCESSED"));
        mvc.perform(eventRequest("svc:content-service", report.contentBody("NEWS", null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("DUPLICATE"));
    }

    @Test
    void contentCommentReportCarriesItsNewsAsContext() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        UUID newsId = UUID.randomUUID();
        var expected = report.expected(ModerationSource.CONTENT, TargetType.NEWS_COMMENT, newsId);
        when(moderation.report(expected)).thenReturn(true);

        mvc.perform(eventRequest("svc:content-service", report.contentBody("NEWS_COMMENT", newsId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("PROCESSED"));
        verify(moderation).report(expected);
    }

    @Test
    void contentCommentReportWithoutItsNewsIsRejectedAndUnknownContentTargetsAreIgnored() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        mvc.perform(eventRequest("svc:content-service", report.contentBody("NEWS_COMMENT", null)))
                .andExpect(status().isBadRequest());
        // Community hedef türleri Content kaynağında geçerli değildir.
        mvc.perform(eventRequest("svc:content-service", report.contentBody("POST", null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome").value("IGNORED"));
        verifyNoInteractions(moderation);
    }

    @Test
    void producerMustMatchTheCallingServiceIdentity() throws Exception {
        var report = new ReportFixture(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

        // Community kimliği Content üreticisi gibi davranamaz; Content kimliği Community üreticisi gibi davranamaz.
        mvc.perform(eventRequest("svc:community-service", report.contentBody("NEWS", null))).andExpect(status().isForbidden());
        mvc.perform(eventRequest("svc:content-service", report.body("community-service", "ContentReported", "POST")))
                .andExpect(status().isForbidden());
        mvc.perform(eventRequest("svc:content-service", report.body("content-service", "NewsUpvoted", "NEWS")))
                .andExpect(status().isUnprocessableContent());
        verifyNoInteractions(moderation);
    }

    private static MockHttpServletRequestBuilder eventRequest(String subject, String body) {
        return post(EVENTS).with(csrf()).with(jwt().jwt(token -> token.subject(subject))
                        .authorities(new SimpleGrantedAuthority("SCOPE_events:ingest")))
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private record ReportFixture(UUID eventId, UUID reportId, UUID postId, UUID authorId) {
        CommunityModeration.Report expected(ModerationSource source, TargetType targetType) {
            return expected(source, targetType, null);
        }

        CommunityModeration.Report expected(ModerationSource source, TargetType targetType, UUID contextId) {
            return new CommunityModeration.Report(eventId, reportId, source, targetType, postId, authorId, REPORTED_AT,
                    REPORTED_AT, contextId);
        }

        String body(String producer, String type, String targetType) {
            return """
                    {"eventId":"%s","eventType":"%s","eventVersion":1,"occurredAt":"%s",
                    "producer":"%s","aggregateId":"%s","payload":{"reportId":"%s","targetType":"%s",
                    "targetId":"%s","targetAuthorId":"%s","reporterId":"%s","reason":"OTHER","reportedAt":"%s"}}
                    """.formatted(eventId, type, REPORTED_AT, producer, postId, reportId, targetType, postId,
                    authorId, UUID.randomUUID(), REPORTED_AT);
        }

        /** Content'in ContentReported v1 zarfı: hedef türü NEWS ya da NEWS_COMMENT; yorum raporunda haberin kimliği. */
        String contentBody(String targetType, UUID contentId) {
            String context = contentId == null ? "" : ",\"contentId\":\"%s\"".formatted(contentId);
            return """
                    {"eventId":"%s","eventType":"ContentReported","eventVersion":1,"occurredAt":"%s",
                    "producer":"content-service","aggregateId":"%s","payload":{"reportId":"%s","targetType":"%s",
                    "targetId":"%s","targetAuthorId":"%s","reporterId":"%s","reason":"SPAM","reportedAt":"%s"%s}}
                    """.formatted(eventId, REPORTED_AT, reportId, reportId, targetType, postId, authorId, UUID.randomUUID(),
                    REPORTED_AT, context);
        }
    }
}
