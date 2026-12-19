package com.ltz.community.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ltz.community.api.dto.response.LikeStateResponse;
import com.ltz.community.api.dto.response.VoteStateResponse;
import com.ltz.community.application.port.CurrentUserPort;
import com.ltz.community.domain.entity.Post;
import com.ltz.community.domain.enums.PostVote;
import com.ltz.community.domain.exception.AuthenticationRequiredException;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.infrastructure.persistence.repository.PostLikeRepository;
import com.ltz.community.infrastructure.persistence.repository.PostRepository;

/** Servis dallarını (yarış sonucu, kimlik yokluğu, oy çevirme) mock'larla doğrular; gerçek veritabanı davranışı entegrasyon testindedir. */
class PostLikeServiceTest {

	private static final Instant NOW = Instant.parse("2026-10-21T10:00:00Z");
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID POST_ID = UUID.randomUUID();

	private final PostRepository postRepository = mock(PostRepository.class);
	private final PostLikeRepository postLikeRepository = mock(PostLikeRepository.class);
	private final PostAccess postAccess = mock(PostAccess.class);
	private final CurrentUserPort currentUser = mock(CurrentUserPort.class);
	private final InteractionEvents interactionEvents = mock(InteractionEvents.class);
	private final PostLikeService service = new PostLikeService(postRepository, postLikeRepository, postAccess,
			interactionEvents, currentUser, Clock.fixed(NOW, ZoneOffset.UTC));
	private Post post;

	@BeforeEach
	void authenticate() {
		when(currentUser.requireUserId()).thenReturn(USER_ID);
		post = Post.publish(UUID.randomUUID(), "gönderi", NOW);
		when(postAccess.loadViewable(POST_ID, USER_ID)).thenReturn(post);
		when(postAccess.loadInteractable(POST_ID, USER_ID)).thenReturn(post);
		when(postRepository.findLikeCountById(POST_ID)).thenReturn(Optional.of(4));
		when(postRepository.findVoteCountsById(POST_ID)).thenReturn(Optional.of(counts(4, 2)));
	}

	@Test
	void newLikeInsertsRowAndIncrementsCounter() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "UP")).thenReturn(1);
		when(postRepository.incrementLikeCount(POST_ID)).thenReturn(1);

		assertThat(service.like(POST_ID)).isEqualTo(new LikeStateResponse(POST_ID, true, 4));
		verify(postRepository).incrementLikeCount(POST_ID);
		verify(interactionEvents).postLiked(post, USER_ID);
	}

	@Test
	void repeatedLikeLeavesCounterAndNotificationsUntouched() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "UP")).thenReturn(0);
		when(postLikeRepository.changeVote(POST_ID, USER_ID, PostVote.UP)).thenReturn(0);

		assertThat(service.like(POST_ID).liked()).isTrue();
		verify(postRepository, never()).incrementLikeCount(any());
		verify(interactionEvents, never()).postLiked(any(), any());
	}

	@Test
	void likeFailsWhenThePostStopsBeingVisibleDuringTheRace() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "UP")).thenReturn(1);
		when(postRepository.incrementLikeCount(POST_ID)).thenReturn(0);

		assertThatThrownBy(() -> service.like(POST_ID)).isInstanceOf(PostNotFoundException.class);
		verify(interactionEvents, never()).postLiked(any(), any());
	}

	@Test
	void unlikeRemovesOnlyAnUpvote() {
		when(postLikeRepository.deleteVote(POST_ID, USER_ID, PostVote.UP)).thenReturn(1);
		assertThat(service.unlike(POST_ID)).isEqualTo(new LikeStateResponse(POST_ID, false, 4));
		verify(postRepository).decrementLikeCount(POST_ID);

		when(postLikeRepository.deleteVote(POST_ID, USER_ID, PostVote.UP)).thenReturn(0);
		service.unlike(POST_ID);
		verify(postRepository).decrementLikeCount(POST_ID);
		verify(postLikeRepository, never()).deleteVote(POST_ID, USER_ID, PostVote.DOWN);
	}

	@Test
	void newDownvoteIncrementsDownvoteCounterAndPublishesDownvoteEvent() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "DOWN")).thenReturn(1);
		when(postRepository.incrementDownvoteCount(POST_ID)).thenReturn(1);

		assertThat(service.vote(POST_ID, PostVote.DOWN)).isEqualTo(new VoteStateResponse(POST_ID, PostVote.DOWN, 4, 2));
		verify(postRepository).incrementDownvoteCount(POST_ID);
		verify(postRepository, never()).incrementLikeCount(any());
		verify(interactionEvents).postDownvoted(post, USER_ID);
		verify(interactionEvents, never()).postLiked(any(), any());
	}

	@Test
	void changingVoteMovesTheCountBetweenCountersAndNotifiesTheNewDirection() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "UP")).thenReturn(0);
		when(postLikeRepository.changeVote(POST_ID, USER_ID, PostVote.UP)).thenReturn(1);
		when(postRepository.incrementLikeCount(POST_ID)).thenReturn(1);

		assertThat(service.vote(POST_ID, PostVote.UP).myVote()).isEqualTo(PostVote.UP);
		verify(postRepository).decrementDownvoteCount(POST_ID);
		verify(postRepository).incrementLikeCount(POST_ID);
		verify(interactionEvents).postLiked(post, USER_ID);
	}

	@Test
	void changingUpToDownDecrementsLikes() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "DOWN")).thenReturn(0);
		when(postLikeRepository.changeVote(POST_ID, USER_ID, PostVote.DOWN)).thenReturn(1);
		when(postRepository.incrementDownvoteCount(POST_ID)).thenReturn(1);

		service.vote(POST_ID, PostVote.DOWN);
		verify(postRepository).decrementLikeCount(POST_ID);
		verify(interactionEvents).postDownvoted(post, USER_ID);
	}

	@Test
	void repeatingTheSameVoteChangesNothing() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "DOWN")).thenReturn(0);
		when(postLikeRepository.changeVote(POST_ID, USER_ID, PostVote.DOWN)).thenReturn(0);

		assertThat(service.vote(POST_ID, PostVote.DOWN).myVote()).isEqualTo(PostVote.DOWN);
		verify(postRepository, never()).incrementDownvoteCount(any());
		verify(postRepository, never()).decrementLikeCount(any());
		verify(interactionEvents, never()).postDownvoted(any(), any());
	}

	@Test
	void removeVoteRemovesWhicheverDirectionExists() {
		when(postLikeRepository.deleteVote(POST_ID, USER_ID, PostVote.UP)).thenReturn(0);
		when(postLikeRepository.deleteVote(POST_ID, USER_ID, PostVote.DOWN)).thenReturn(1);

		assertThat(service.removeVote(POST_ID)).isEqualTo(new VoteStateResponse(POST_ID, null, 4, 2));
		verify(postRepository).decrementDownvoteCount(POST_ID);
		verify(postRepository, never()).decrementLikeCount(any());
	}

	@Test
	void removeVoteOfAnUpvoteDoesNotTouchDownvotes() {
		when(postLikeRepository.deleteVote(POST_ID, USER_ID, PostVote.UP)).thenReturn(1);

		service.removeVote(POST_ID);
		verify(postRepository).decrementLikeCount(POST_ID);
		verify(postLikeRepository, never()).deleteVote(POST_ID, USER_ID, PostVote.DOWN);
	}

	@Test
	void unauthenticatedCallerIsRejectedBeforeAnyWork() {
		when(currentUser.requireUserId()).thenThrow(new AuthenticationRequiredException("Authentication is required."));

		assertThatThrownBy(() -> service.like(POST_ID)).isInstanceOf(AuthenticationRequiredException.class);
		assertThatThrownBy(() -> service.unlike(POST_ID)).isInstanceOf(AuthenticationRequiredException.class);
		assertThatThrownBy(() -> service.vote(POST_ID, PostVote.DOWN)).isInstanceOf(AuthenticationRequiredException.class);
		assertThatThrownBy(() -> service.removeVote(POST_ID)).isInstanceOf(AuthenticationRequiredException.class);
		verify(postLikeRepository, never()).insertVoteIfAbsent(any(), any(), any(), any());
	}

	@Test
	void missingCounterRowIsReportedAsNotFound() {
		when(postLikeRepository.insertVoteIfAbsent(POST_ID, USER_ID, NOW, "UP")).thenReturn(0);
		when(postRepository.findLikeCountById(POST_ID)).thenReturn(Optional.empty());
		when(postRepository.findVoteCountsById(POST_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.like(POST_ID)).isInstanceOf(PostNotFoundException.class);
		assertThatThrownBy(() -> service.vote(POST_ID, PostVote.UP)).isInstanceOf(PostNotFoundException.class);
	}

	private static PostRepository.VoteCounts counts(int up, int down) {
		return new PostRepository.VoteCounts() {
			@Override
			public int getUpvoteCount() {
				return up;
			}

			@Override
			public int getDownvoteCount() {
				return down;
			}
		};
	}
}
