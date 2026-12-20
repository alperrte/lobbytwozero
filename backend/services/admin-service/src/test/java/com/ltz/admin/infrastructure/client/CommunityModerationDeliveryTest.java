package com.ltz.admin.infrastructure.client;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore;
import com.ltz.admin.infrastructure.persistence.ModerationDeliveryStore.Pending;
import org.junit.jupiter.api.Test;
import com.ltz.admin.domain.enums.DeliveryFailure;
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
    private static final String HARDWARE = "http://hardware.test";

    @Test
    void retryUsesTheSameEventAndAcceptsDuplicateAcknowledgment() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, HARDWARE,
                "fixture-client", new MockEnvironment());
        var first = new Pending(UUID.randomUUID(), UUID.randomUUID(), "community-service", "POST", UUID.randomUUID(),
                "HIDE", Instant.EPOCH, 1);
        var retry = new Pending(first.id(), first.caseId(), first.sourceService(), first.targetType(), first.targetId(),
                first.action(), first.createdAt(), 2);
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
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, HARDWARE,
                "fixture-client", new MockEnvironment());
        var pending = new Pending(UUID.randomUUID(), UUID.randomUUID(), "community-service", "COMMENT",
                UUID.randomUUID(), "DISMISS", Instant.EPOCH, 1);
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
    void aHardwareDecisionIsDeliveredToHardwareWithItsDecisionTime() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, HARDWARE,
                "fixture-client", new MockEnvironment());
        var pending = new Pending(UUID.randomUUID(), UUID.randomUUID(), "hardware-service", "HARDWARE_REVIEW",
                UUID.randomUUID(), "HIDE", Instant.EPOCH, 1);
        when(store.claim()).thenReturn(Optional.of(pending));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andExpect(jsonPath("$.audience").value("hardware-service"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(HARDWARE + "/internal/events"))
                .andExpect(jsonPath("$.eventId").value(pending.id().toString()))
                .andExpect(jsonPath("$.eventType").value("ModerationActionTaken"))
                .andExpect(jsonPath("$.payload.targetType").value("HARDWARE_REVIEW"))
                .andExpect(jsonPath("$.payload.action").value("HIDE"))
                .andExpect(jsonPath("$.payload.decidedAt").value("1970-01-01T00:00:00Z"))
                .andRespond(withSuccess("{\"eventId\":\"" + pending.id() + "\",\"outcome\":\"PROCESSED\"}",
                        MediaType.APPLICATION_JSON));

        delivery.deliverNext();

        verify(store).applied(pending);
        server.verify();
    }

    @Test
    void aHardwareBusinessRejectionFailsTheDecisionAtOnceWithItsReason() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, HARDWARE,
                "fixture-client", new MockEnvironment());
        var pending = new Pending(UUID.randomUUID(), UUID.randomUUID(), "hardware-service", "HARDWARE_REVIEW",
                UUID.randomUUID(), "RESTORE", Instant.EPOCH, 1);
        when(store.claim()).thenReturn(Optional.of(pending));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(HARDWARE + "/internal/events"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("{\"status\":422,\"code\":\"HARDWARE_PRODUCT_INACTIVE\"}"));

        delivery.deliverNext();

        verify(store).reject(pending, DeliveryFailure.HARDWARE_PRODUCT_INACTIVE);
        verify(store, never()).defer(pending);
        server.verify();
    }

    @Test
    void anUnknownHardwareRejectionCodeIsStillPermanentButATransientErrorIsRetried() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, HARDWARE,
                "fixture-client", new MockEnvironment());
        var rejected = new Pending(UUID.randomUUID(), UUID.randomUUID(), "hardware-service", "DEAL_POST",
                UUID.randomUUID(), "RESTORE", Instant.EPOCH, 1);
        var conflicted = new Pending(UUID.randomUUID(), UUID.randomUUID(), "hardware-service", "DEAL_POST",
                UUID.randomUUID(), "HIDE", Instant.EPOCH, 1);
        when(store.claim()).thenReturn(Optional.of(rejected)).thenReturn(Optional.of(conflicted));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(HARDWARE + "/internal/events"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT));
        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(HARDWARE + "/internal/events"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        delivery.deliverNext();
        delivery.deliverNext();

        verify(store).reject(rejected, DeliveryFailure.TARGET_REJECTED);
        verify(store).defer(conflicted);
        server.verify();
    }

    @Test
    void communityKeepsRetryingEveryClientError() {
        var store = mock(ModerationDeliveryStore.class);
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var delivery = new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, HARDWARE,
                "fixture-client", new MockEnvironment());
        var pending = new Pending(UUID.randomUUID(), UUID.randomUUID(), "community-service", "POST",
                UUID.randomUUID(), "RESTORE", Instant.EPOCH, 1);
        when(store.claim()).thenReturn(Optional.of(pending));

        server.expect(requestTo(AUTH + "/internal/v1/service-tokens"))
                .andRespond(withSuccess("{\"accessToken\":\"fixture-token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(COMMUNITY + "/internal/events"))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT));

        delivery.deliverNext();

        verify(store).defer(pending);
        verify(store, never()).reject(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        server.verify();
    }

    @Test
    void blankSecretNeverClaimsAndWarnsAtMostOnceWhileDecisionsAreWaiting() {
        var store = mock(ModerationDeliveryStore.class);
        when(store.hasDue()).thenReturn(true);
        var delivery = new CommunityModerationDelivery(store, RestClient.builder(), AUTH, COMMUNITY, HARDWARE, "",
                new MockEnvironment());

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

        assertThatThrownBy(() -> new CommunityModerationDelivery(store, builder, AUTH, COMMUNITY, HARDWARE, " ",
                environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AUTH_ADMIN_SERVICE_CLIENT_SECRET");
    }
}
