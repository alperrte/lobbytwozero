package com.ltz.recommendation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ltz.recommendation.application.port.PersonalizationSource.Actor;
import com.ltz.recommendation.application.port.PlayerCandidateSource;
import com.ltz.recommendation.application.port.PlayerCandidateSource.Candidate;
import com.ltz.recommendation.application.port.PlayerCandidateSource.Taste;
import com.ltz.recommendation.application.port.SocialRelationSource;
import com.ltz.recommendation.application.service.PlayerRecommendationService.Kind;
import com.ltz.recommendation.domain.exception.RecommendationRequestException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** REC-14: bekleyen arkadaşlık isteğinin iki yönündeki kişiler arkadaş önerisine girmez; benzer oyuncular etkilenmez. */
class PlayerRecommendationServiceTest {
    private static final Actor ACTOR = new Actor(new UUID(0, 7), "Bearer user");
    private static final UUID INCOMING = new UUID(3, 1);
    private static final UUID OUTGOING = new UUID(3, 2);
    private static final UUID STRANGER = new UUID(3, 3);

    private final PlayerCandidateSource source = mock(PlayerCandidateSource.class);
    private final SocialRelationSource relations = mock(SocialRelationSource.class);
    private final PlayerRecommendationService service = new PlayerRecommendationService(source, relations,
            mock(PersonalizedRecommendationService.class), mock(RecommendationRateLimiter.class),
            Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), ZoneOffset.UTC));

    private void givenCandidates() {
        Taste shared = new Taste(Set.of("rpg"), Set.of("pc"), Set.of());
        when(source.viewer(ACTOR)).thenReturn(shared);
        when(source.candidates(ACTOR, true, null, null)).thenReturn(new PlayerCandidateSource.Scan(
                List.of(new Candidate(INCOMING, shared), new Candidate(OUTGOING, shared), new Candidate(STRANGER, shared)), false));
    }

    @Test
    void friendSuggestionsSkipBothDirectionsOfPendingRequests() {
        givenCandidates();
        when(relations.pendingRequestPeers(ACTOR)).thenReturn(Set.of(INCOMING, OUTGOING));
        var result = service.recommend(ACTOR, Kind.FRIEND_SUGGESTIONS, null, null, null);
        assertThat(result.items()).extracting(PlayerRecommendationService.Item::userId).containsExactly(STRANGER);
    }

    @Test
    void similarPlayersDoNotReadPendingRequests() {
        givenCandidates();
        var result = service.recommend(ACTOR, Kind.SIMILAR_PLAYERS, null, null, null);
        assertThat(result.items()).hasSize(3);
        verifyNoInteractions(relations);
    }

    @Test
    void unavailablePendingRequestListStopsFriendSuggestions() {
        givenCandidates();
        when(relations.pendingRequestPeers(ACTOR)).thenThrow(new RecommendationRequestException(503, "SOURCE_UNAVAILABLE"));
        assertThatThrownBy(() -> service.recommend(ACTOR, Kind.FRIEND_SUGGESTIONS, null, null, null))
                .isInstanceOfSatisfying(RecommendationRequestException.class, e -> assertThat(e.code()).isEqualTo("SOURCE_UNAVAILABLE"));
    }
}
