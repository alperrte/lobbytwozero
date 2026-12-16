package com.ltz.social.api.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.social.IntegrationTestSupport;

/** messaging → Social arkadaş sorgusu: yalnız messaging servis token'ı ve {@code blocks:check} (ilişki) kapsamı. */
class FriendsCheckTest extends IntegrationTestSupport {

    private static final String PATH = "/internal/v1/friends/check";

    private final UUID user = newUser();

    private static String token(String caller, String scope) {
        return blocksCheckToken(caller, claims -> claims.claim("scope", scope));
    }

    private ResultActions check(String token, UUID userId, List<UUID> others) throws Exception {
        String ids = others.stream().map(id -> "\"" + id + "\"").collect(Collectors.joining(","));
        return mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":\"%s\",\"otherUserIds\":[%s]}".formatted(userId, ids)));
    }

    @Test
    void returnsOnlyFriendsAmongTheAskedUsers() throws Exception {
        UUID friend = newUser();
        UUID other = newUser();
        UUID pending = newUser();
        befriend(user, friend);
        sendRequestAndGetId(user, pending);

        check(token("messaging-service", "blocks:check"), user, List.of(friend, other, pending))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.friendIds.length()").value(1))
                .andExpect(jsonPath("$.friendIds[0]").value(friend.toString()));
    }

    @Test
    void otherCallersAndScopesAreRefused() throws Exception {
        List<UUID> others = List.of(newUser());

        check(token("lfp-service", "blocks:check"), user, others).andExpect(status().isForbidden());
        check(token("messaging-service", "blocks:read"), user, others).andExpect(status().isForbidden());
        mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
    }

    @Test
    void emptyListIsRejected() throws Exception {
        check(token("messaging-service", "blocks:check"), user, List.of()).andExpect(status().isBadRequest());
    }
}
