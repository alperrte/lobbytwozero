package com.ltz.admin.infrastructure.client;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore.Pending;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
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
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CommunityModerationDeliveryTest {
    private static final String AUTH = "http://auth.test";
    private static final String COMMUNITY = "http://community.test";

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
