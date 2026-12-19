package com.ltz.messaging.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ltz.messaging.application.port.FriendCheckUnavailableException;
import com.ltz.messaging.application.port.ServiceTokenPort;
import com.ltz.messaging.infrastructure.config.ServiceClientProperties;

class SocialFriendCheckClientTest {

    private static final String URL = "http://social-service:8080/internal/v1/friends/check";

    private final UUID user = UUID.randomUUID();
    private final UUID friend = UUID.randomUUID();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private SocialFriendCheckClient client() {
        ServiceTokenPort tokens = mock(ServiceTokenPort.class);
        when(tokens.tokenFor("social-service")).thenReturn("token");
        return new SocialFriendCheckClient(builder, tokens, new ServiceClientProperties("http://auth-service:8080",
                "/internal/v1/service-tokens", "messaging-service", "secret", "http://social-service:8080",
                "/internal/v1/blocks/check", "/internal/v1/friends/check"));
    }

    @Test
    void returnsTheFriendsSocialNames() {
        server.expect(requestTo(URL)).andExpect(header("Authorization", "Bearer token"))
                .andRespond(withSuccess("{\"friendIds\":[\"%s\",\"%s\"]}".formatted(friend, UUID.randomUUID()),
                        MediaType.APPLICATION_JSON));

        // Sorulmayan kimlik yok sayılır.
        assertThat(client().friendsAmong(user, List.of(friend))).containsExactly(friend);
        server.verify();
    }

    @Test
    void failureOrIncompleteAnswerIsUnavailable() {
        server.expect(requestTo(URL)).andRespond(withServerError());
        server.expect(requestTo(URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        SocialFriendCheckClient client = client();
        List<UUID> asked = List.of(friend);

        assertThatThrownBy(() -> client.friendsAmong(user, asked))
                .isInstanceOf(FriendCheckUnavailableException.class);
        assertThatThrownBy(() -> client.friendsAmong(user, asked))
                .isInstanceOf(FriendCheckUnavailableException.class);
    }
}
