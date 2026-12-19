package com.ltz.community.api.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ltz.community.api.dto.response.VoteStateResponse;
import com.ltz.community.application.service.PostLikeService;
import com.ltz.community.domain.enums.PostVote;
import com.ltz.community.domain.exception.PostNotFoundException;
import com.ltz.community.infrastructure.security.ProblemDetailSecurityHandler;
import com.ltz.community.infrastructure.security.SecurityConfig;

@WebMvcTest(PostVoteController.class)
@Import({ SecurityConfig.class, ProblemDetailSecurityHandler.class })
class PostVoteControllerTest {

	private static final UUID USER_ID = UUID.fromString("0198a3c2-7b1e-7d44-9a55-3f1c2b4d5e66");
	private static final UUID POST_ID = UUID.fromString("0198a3c2-9999-7d44-9a55-3f1c2b4d5e66");
	private static final String URL = "/api/v1/community/posts/" + POST_ID + "/vote";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PostLikeService postLikeService;

	@Test
	void authenticatedUserDownvotesAPost() throws Exception {
		when(postLikeService.vote(POST_ID, PostVote.DOWN)).thenReturn(new VoteStateResponse(POST_ID, PostVote.DOWN, 3, 1));

		mockMvc.perform(put(URL).with(jwt().jwt(token -> token.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON).content("{\"vote\":\"DOWN\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.postId").value(POST_ID.toString()))
				.andExpect(jsonPath("$.myVote").value("DOWN"))
				.andExpect(jsonPath("$.likeCount").value(3))
				.andExpect(jsonPath("$.downvoteCount").value(1));
	}

	@Test
	void authenticatedUserRemovesTheVote() throws Exception {
		when(postLikeService.removeVote(POST_ID)).thenReturn(new VoteStateResponse(POST_ID, null, 3, 0));

		mockMvc.perform(delete(URL).with(jwt().jwt(token -> token.subject(USER_ID.toString()))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.myVote").doesNotExist())
				.andExpect(jsonPath("$.downvoteCount").value(0));
		verify(postLikeService).removeVote(POST_ID);
	}

	@Test
	void invalidVoteValuesAreRejected() throws Exception {
		for (String body : new String[] { "{}", "{\"vote\":\"down\"}", "{\"vote\":1}", "{\"vote\":\"SIDE\"}" }) {
			mockMvc.perform(put(URL).with(jwt().jwt(token -> token.subject(USER_ID.toString())))
					.contentType(MediaType.APPLICATION_JSON).content(body))
					.andExpect(status().isBadRequest())
					.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		}
		verifyNoInteractions(postLikeService);
	}

	@Test
	void anonymousCallersAreRejectedAndUnknownPostIsNotFound() throws Exception {
		mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("{\"vote\":\"UP\"}"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(delete(URL)).andExpect(status().isUnauthorized());
		verifyNoInteractions(postLikeService);

		when(postLikeService.vote(POST_ID, PostVote.UP)).thenThrow(new PostNotFoundException());
		mockMvc.perform(put(URL).with(jwt().jwt(token -> token.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON).content("{\"vote\":\"UP\"}"))
				.andExpect(status().isNotFound());
	}
}
