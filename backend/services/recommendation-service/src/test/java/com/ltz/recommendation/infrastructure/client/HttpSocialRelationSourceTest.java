package com.ltz.recommendation.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ltz.recommendation.application.port.PersonalizationSource.Actor;
import com.ltz.recommendation.domain.exception.RecommendationRequestException;
import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Social ilişki listeleri izleyicinin token'ıyla okunur; eksik veya bozuk liste boş liste sayılmaz. */
class HttpSocialRelationSourceTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final UUID ME = new UUID(0, 7);
    private static final UUID PEER = new UUID(3, 1);
    private static final UUID OTHER = new UUID(3, 2);
    private static final Actor ACTOR = new Actor(ME, "Bearer user");

    private static String page(String next, String... items) {
        return "{\"items\":[" + String.join(",", items) + "],\"nextCursor\":" + (next == null ? "null" : "\"" + next + "\"") + "}";
    }

    private static String block(UUID id) {
        return "{\"blockedUserId\":\"" + id + "\",\"createdAt\":\"2026-12-01T10:00:00Z\"}";
    }

    private static String request(UUID sender, UUID receiver, String status) {
        return "{\"id\":\"" + new UUID(4, 1) + "\",\"senderId\":\"" + sender + "\",\"receiverId\":\"" + receiver
                + "\",\"status\":\"" + status + "\",\"createdAt\":\"2026-12-01T10:00:00Z\",\"respondedAt\":null}";
    }

    private static HttpSocialRelationSource source(RecommendationHttpClient http) {
        return new HttpSocialRelationSource(http, "http://social.local");
    }

    private static RecommendationHttpClient replies(String... bodies) {
        RecommendationHttpClient http = mock(RecommendationHttpClient.class);
        var stub = when(http.get(any(), eq("Bearer user")));
        for (String body : bodies) stub = stub.thenReturn((JsonNode) JSON.readTree(body));
        return http;
    }

    private static boolean uri(URI uri, String expected) {
        return uri.toString().equals(expected);
    }

    @Test
    void readsEveryBlockPageWithTheViewerTokenAndEncodesTheOpaqueCursor() {
        var http = replies(page("a+b/c=", block(PEER)), page(null, block(OTHER)));
        assertThat(source(http).blockedByViewer(ACTOR)).containsExactlyInAnyOrder(PEER, OTHER);
        verify(http).get(argThat((URI uri) -> uri(uri, "http://social.local/api/v1/social/blocks?limit=50")), eq("Bearer user"));
        verify(http).get(argThat((URI uri) -> uri(uri, "http://social.local/api/v1/social/blocks?limit=50&cursor=a%2Bb%2Fc%3D")),
                eq("Bearer user"));
    }

    @Test
    void pendingPeersCoverIncomingSendersAndOutgoingReceivers() {
        var http = replies(page(null, request(PEER, ME, "PENDING")), page(null, request(ME, OTHER, "PENDING")));
        assertThat(source(http).pendingRequestPeers(ACTOR)).containsExactlyInAnyOrder(PEER, OTHER);
        verify(http).get(argThat((URI uri) -> uri(uri, "http://social.local/api/v1/social/friend-requests/incoming?limit=50")),
                eq("Bearer user"));
        verify(http).get(argThat((URI uri) -> uri(uri, "http://social.local/api/v1/social/friend-requests/outgoing?limit=50")),
                eq("Bearer user"));
    }

    @Test
    void contractViolationsAreUnavailableNeverAnEmptyList() {
        for (String body : new String[] {
                page(null, block(ME)),
                "{\"items\":{},\"nextCursor\":null}",
                "{\"items\":[]}",
                page(null, "{\"blockedUserId\":\"x\"}"),
                "{\"items\":[],\"nextCursor\":7}",
                "{\"items\":[],\"nextCursor\":\" \"}",
                "{\"items\":[],\"nextCursor\":\"" + "c".repeat(HttpSocialRelationSource.MAX_CURSOR_LENGTH + 1) + "\"}"}) {
            assertThatThrownBy(() -> source(replies(body)).blockedByViewer(ACTOR)).as(body)
                    .isInstanceOfSatisfying(RecommendationRequestException.class, e -> assertThat(e.code()).isEqualTo("SOURCE_UNAVAILABLE"));
        }
        for (String body : new String[] {
                page(null, request(PEER, ME, "ACCEPTED")),
                page(null, request(PEER, OTHER, "PENDING")),
                page(null, request(ME, ME, "PENDING")),
                page(null, request(PEER, ME, "PENDING").replace("\"status\":\"PENDING\"", "\"status\":null"))}) {
            assertThatThrownBy(() -> source(replies(body)).pendingRequestPeers(ACTOR)).as(body)
                    .isInstanceOfSatisfying(RecommendationRequestException.class, e -> assertThat(e.code()).isEqualTo("SOURCE_UNAVAILABLE"));
        }
    }

    @Test
    void listLongerThanThePageLimitFailsClosed() {
        String[] pages = new String[HttpSocialRelationSource.MAX_PAGES];
        for (int index = 0; index < pages.length; index++) pages[index] = page("next-" + index, block(new UUID(5, index)));
        var http = replies(pages);
        var source = source(http);
        assertThatThrownBy(() -> source.blockedByViewer(ACTOR)).isInstanceOfSatisfying(RecommendationRequestException.class,
                e -> assertThat(e.code()).isEqualTo("SOURCE_UNAVAILABLE"));
        verify(http, times(HttpSocialRelationSource.MAX_PAGES)).get(any(), any());
    }

    @Test
    void unavailableOrUnconfiguredSocialPropagatesAndIsNotRetried() {
        RecommendationHttpClient http = mock(RecommendationHttpClient.class);
        when(http.get(any(), any())).thenThrow(new RecommendationRequestException(503, "SOURCE_UNAVAILABLE"));
        var source = source(http);
        assertThatThrownBy(() -> source.pendingRequestPeers(ACTOR)).isInstanceOf(RecommendationRequestException.class);
        verify(http, times(1)).get(any(), any());
        var unconfigured = new HttpSocialRelationSource(http, "");
        assertThatThrownBy(() -> unconfigured.blockedByViewer(ACTOR))
                .isInstanceOfSatisfying(RecommendationRequestException.class, e -> assertThat(e.code()).isEqualTo("SOURCE_UNAVAILABLE"));
    }
}
