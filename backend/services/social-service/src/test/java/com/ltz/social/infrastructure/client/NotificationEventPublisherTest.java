package com.ltz.social.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ltz.social.application.port.EventEnvelope;
import com.ltz.social.infrastructure.config.ServiceClientProperties;

import tools.jackson.databind.json.JsonMapper;

/** Arkadaşlık bildirim olayları notification-service'e Auth servis token'ıyla iletilir (SOC-13). */
class NotificationEventPublisherTest {

    @Test
    void arkadaslikOlaylariBildirimServisineGiderDigerleriGitmez() {
        StubServiceTokens tokens = new StubServiceTokens();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        NotificationEventPublisher publisher = new NotificationEventPublisher(builder, tokens,
                JsonMapper.builder().build(), new ServiceClientProperties("http://auth-service:8080",
                        "/internal/v1/service-tokens", "social-service", "secret", "http://community-service:8080",
                        "http://user-service:8080", "http://notification-service:8080"));
        server.expect(once(), requestTo("http://notification-service:8080/internal/events"))
                .andExpect(header("Authorization", "Bearer " + StubServiceTokens.TOKEN))
                .andExpect(jsonPath("$.eventType").value("FriendRequestSent"))
                .andExpect(jsonPath("$.producer").value("social-service"))
                .andRespond(withSuccess());

        publisher.publish(new EventEnvelope(UUID.randomUUID(), "FriendRequestSent", 1,
                Instant.parse("2026-12-15T10:00:00Z"), "social-service", UUID.randomUUID(), "{}"));

        server.verify();
        assertThat(tokens.requestedAudiences).containsExactly("notification-service");
        assertThat(publisher.handles("FriendRequestAccepted")).isTrue();
        assertThat(publisher.handles("UserBlocked")).isFalse();
        assertThat(publisher.handles("FriendshipChanged")).isFalse();
    }
}
