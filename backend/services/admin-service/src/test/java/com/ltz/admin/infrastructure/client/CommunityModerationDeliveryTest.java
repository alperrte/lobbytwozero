package com.ltz.admin.infrastructure.client;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore.Pending;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CommunityModerationDeliveryTest {
    private static final String AUTH = "http://auth.test";
    private static final String COMMUNITY = "http://community.test";
    private static final String CONTENT = "http://content.test";

    private static Pending contentDecision(String targetType, String action) {
        return new Pending(UUID.randomUUID(), UUID.randomUUID(), targetType, UUID.randomUUID(), action, Instant.EPOCH, 1,
                "content-service", UUID.randomUUID(), "MODERATOR", "Reviewed the report");
    }

    private static CommunityModerationDelivery contentDelivery(ModerationDeliveryStore store, RestClient.Builder builder) {
        return new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, CONTENT, "fixture-client", new MockEnvironment());
    }

    @Test
    void retryUsesTheSameEventAndAcceptsDuplicateAcknowledgment() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, "fixture-client", new MockEnvironment());
        var first = new Pending(UUID.randomUUID(), UUID.randomUUID(), "POST", UUID.randomUUID(), "HIDE", Instant.EPOCH, 1);
        var retry = new Pending(first.id(), first.caseId(), first.targetType(), first.targetId(), first.action(),
                first.createdAt(), 2);
        when(store.claim()).thenReturn(Optional.of(first)).thenReturn(Optional.of(retry));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andExpect(jsonPath("$.audience").value("community-service"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(COMMUNITY + "/internal/events"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer fixture-token"))
                .andExpect(jsonPath("$.eventId").value(first.id().toString()))
                .andExpect(jsonPath("$.payload.targetId").value(first.targetId().toString()))
                .andRespond(withServerError());
        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(COMMUNITY + "/internal/events"))
                .andExpect(jsonPath("$.eventId").value(first.id().toString()))
                .andExpect(jsonPath("$.producer").value("admin-service"))
                .andExpect(jsonPath("$.payload.action").value("HIDE"))
                .andRespond(withSuccess("{\"eventId\":\"" + first.id() + "\",\"outcome\":\"DUPLICATE\"}",
                        MediaType.APPLICATION_JSON));

        delivery.deliverNext();
        delivery.deliverNext();

        var order = inOrder(store);
        order.verify(store).defer(first);
        order.verify(store).applied(retry);
        server.verify();
    }

    @Test
    void aCommentDismissalIsDeliveredWithItsTargetTypeAndAction() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, "fixture-client", new MockEnvironment());
        var pending = new Pending(UUID.randomUUID(), UUID.randomUUID(), "COMMENT", UUID.randomUUID(), "DISMISS",
                Instant.EPOCH, 1);
        when(store.claim()).thenReturn(Optional.of(pending));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(COMMUNITY + "/internal/events"))
                .andExpect(jsonPath("$.aggregateId").value(pending.targetId().toString()))
                .andExpect(jsonPath("$.payload.targetType").value("COMMENT"))
                .andExpect(jsonPath("$.payload.targetId").value(pending.targetId().toString()))
                .andExpect(jsonPath("$.payload.action").value("DISMISS"))
                .andRespond(withSuccess("{\"eventId\":\"" + pending.id() + "\",\"outcome\":\"PROCESSED\"}",
                        MediaType.APPLICATION_JSON));

        delivery.deliverNext();

        verify(store).applied(pending);
        server.verify();
    }

    @Test
    void aContentNewsRemovalGoesToContentWithItsOwnAudienceContractAndActor() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var pending = contentDecision("NEWS", "HIDE");
        when(store.claim()).thenReturn(Optional.of(pending));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andExpect(jsonPath("$.clientId").value("admin-service"))
                .andExpect(jsonPath("$.audience").value("content-service"))
                .andRespond(withSuccess("{\"accessToken\":\"content-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(CONTENT + "/internal/events"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer content-token"))
                .andExpect(jsonPath("$.eventType").value("ModerationActionTaken"))
                .andExpect(jsonPath("$.payload.targetType").value("CONTENT"))
                .andExpect(jsonPath("$.payload.action").value("REMOVE"))
                .andExpect(jsonPath("$.payload.moderatorId").value(pending.actorId().toString()))
                .andExpect(jsonPath("$.payload.moderatorRole").value("MODERATOR"))
                .andExpect(jsonPath("$.payload.reason").value("Reviewed the report"))
                .andRespond(withSuccess("{\"eventId\":\"" + pending.id() + "\",\"outcome\":\"PROCESSED\"}",
                        MediaType.APPLICATION_JSON));

        contentDelivery(store, builder).deliverNext();

        verify(store).applied(pending);
        server.verify();
    }

    @Test
    void aCommentDecisionKeepsItsTargetTypeAndAPermanentContentRejectionFailsTheDecision() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var pending = contentDecision("NEWS_COMMENT", "DISMISS");
        when(store.claim()).thenReturn(Optional.of(pending));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"content-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(CONTENT + "/internal/events"))
                .andExpect(jsonPath("$.payload.targetType").value("NEWS_COMMENT"))
                .andExpect(jsonPath("$.payload.action").value("DISMISS"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT));

        contentDelivery(store, builder).deliverNext();

        verify(store).reject(pending);
        verify(store, never()).defer(pending);
        server.verify();
    }

    @Test
    void contentRateLimitsAndUnauthorizedResponsesAreRetriedLater() {
        for (HttpStatus status : new HttpStatus[] { HttpStatus.TOO_MANY_REQUESTS, HttpStatus.UNAUTHORIZED }) {
            var store = mock(ModerationDeliveryStore.class);
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            var pending = contentDecision("NEWS", "RESTORE");
            when(store.claim()).thenReturn(Optional.of(pending));
            server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                    .andRespond(withSuccess("{\"accessToken\":\"content-token\"}", MediaType.APPLICATION_JSON));
            server.expect(requestTo(CONTENT + "/internal/events")).andRespond(withStatus(status));

            contentDelivery(store, builder).deliverNext();

            verify(store).defer(pending);
            verify(store, never()).reject(pending);
            server.verify();
        }
    }

    @Test
    void aMissingServiceTokenOrAWrongAcknowledgementDefersTheDecision() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var noToken = contentDecision("NEWS", "HIDE");
        var wrongAck = contentDecision("NEWS", "HIDE");
        when(store.claim()).thenReturn(Optional.of(noToken)).thenReturn(Optional.of(wrongAck));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\" \"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"content-token\"}", MediaType.APPLICATION_JSON));
        // Alıcı başka bir olayı onaylarsa karar uygulanmış sayılmaz.
        server.expect(requestTo(CONTENT + "/internal/events"))
                .andRespond(withSuccess("{\"eventId\":\"" + UUID.randomUUID() + "\",\"outcome\":\"PROCESSED\"}",
                        MediaType.APPLICATION_JSON));

        var delivery = contentDelivery(store, builder);
        delivery.deliverNext();
        delivery.deliverNext();

        verify(store).defer(noToken);
        verify(store).defer(wrongAck);
        verify(store, never()).applied(wrongAck);
        server.verify();
    }

    @Test
    void blankSecretNeverClaimsAndWarnsAtMostOnceWhileDecisionsAreWaiting() {
        var store = mock(ModerationDeliveryStore.class);
        when(store.hasDue()).thenReturn(true);
        var delivery = new CommunityModerationDelivery(store, RestClient.builder(), AUTH, COMMUNITY, "", new MockEnvironment());

        delivery.deliverNext();
        delivery.deliverNext();

        verify(store, times(1)).hasDue();
        verify(store, never()).claim();
        verifyNoMoreInteractions(store);
    }

    @Test
    void productionProfileRefusesToStartWithoutTheServiceSecret() {
        var store = mock(ModerationDeliveryStore.class);
        var environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        var builder = RestClient.builder();

        assertThatThrownBy(() -> new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, " ", environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AUTH_ADMIN_SERVICE_CLIENT_SECRET");
    }
}
