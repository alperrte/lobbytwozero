package com.ltz.messaging.infrastructure.client;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ltz.messaging.application.port.FriendCheckPort;
import com.ltz.messaging.application.port.FriendCheckUnavailableException;
import com.ltz.messaging.application.port.ServiceTokenPort;
import com.ltz.messaging.application.port.ServiceTokenUnavailableException;
import com.ltz.messaging.infrastructure.config.ServiceClientProperties;

/**
 * social-service {@code POST /internal/v1/friends/check} (Auth: messaging → social, {@code blocks:check} ilişki
 * kapsamı).
 */
public class SocialFriendCheckClient implements FriendCheckPort {

    static final String SOCIAL_AUDIENCE = "social-service";

    record CheckRequest(UUID userId, List<UUID> otherUserIds) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CheckResponse(List<UUID> friendIds) {
    }

    private final RestClient restClient;
    private final ServiceTokenPort serviceTokens;
    private final String friendsCheckPath;

    public SocialFriendCheckClient(RestClient.Builder builder, ServiceTokenPort serviceTokens,
                                   ServiceClientProperties properties) {
        this.restClient = builder.clone().baseUrl(properties.socialServiceUrl()).build();
        this.serviceTokens = serviceTokens;
        this.friendsCheckPath = properties.friendsCheckPath();
    }

    @Override
    public Set<UUID> friendsAmong(UUID userId, Collection<UUID> others) {
        CheckResponse response;
        try {
            String token = serviceTokens.tokenFor(SOCIAL_AUDIENCE);
            response = restClient.post()
                    .uri(friendsCheckPath)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new CheckRequest(userId, List.copyOf(others)))
                    .retrieve()
                    .body(CheckResponse.class);
        } catch (ServiceTokenUnavailableException exception) {
            throw new FriendCheckUnavailableException("No service token for social-service.", exception);
        } catch (RestClientException exception) {
            throw new FriendCheckUnavailableException("Social friend check failed: "
                    + exception.getClass().getSimpleName(), exception);
        }
        if (response == null || response.friendIds() == null) {
            throw new FriendCheckUnavailableException("Social returned no friend check results.");
        }
        return response.friendIds().stream().filter(others::contains).collect(Collectors.toSet());
    }
}
