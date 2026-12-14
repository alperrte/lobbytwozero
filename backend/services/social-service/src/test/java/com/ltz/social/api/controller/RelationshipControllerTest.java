package com.ltz.social.api.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.social.IntegrationTestSupport;

/** Token sahibinin bir başka hesapla ilişkisi (profil sayfasındaki düğmeler). */
class RelationshipControllerTest extends IntegrationTestSupport {

    @Test
    void reportsNoneAndSelf() throws Exception {
        UUID me = newUser();
        UUID other = newUser();

        relationship(me, other).andExpect(jsonPath("$.status").value("NONE"))
                .andExpect(jsonPath("$.userId").value(other.toString()))
                .andExpect(jsonPath("$.requestId").isEmpty());
        relationship(me, me).andExpect(jsonPath("$.status").value("SELF"));
    }

    @Test
    void reportsPendingRequestFromBothSides() throws Exception {
        UUID me = newUser();
        UUID other = newUser();
        UUID requestId = sendRequestAndGetId(me, other);

        relationship(me, other).andExpect(jsonPath("$.status").value("REQUEST_SENT"))
                .andExpect(jsonPath("$.requestId").value(requestId.toString()));
        relationship(other, me).andExpect(jsonPath("$.status").value("REQUEST_RECEIVED"))
                .andExpect(jsonPath("$.requestId").value(requestId.toString()));
    }

    @Test
    void reportsFriendship() throws Exception {
        UUID me = newUser();
        UUID other = newUser();
        befriend(other, me);

        relationship(me, other).andExpect(jsonPath("$.status").value("FRIEND"));
    }

    @Test
    void showsOwnBlockButHidesTheOtherSides() throws Exception {
        UUID me = newUser();
        UUID other = newUser();
        mockMvc.perform(post(SocialApiPaths.BLOCKS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(me))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"blockedUserId\":\"%s\"}".formatted(other)))
                .andExpect(status().isCreated());

        relationship(me, other).andExpect(jsonPath("$.status").value("BLOCKED"));
        relationship(other, me).andExpect(jsonPath("$.status").value("NONE"));
    }

    @Test
    void rejectsAnonymousCallers() throws Exception {
        mockMvc.perform(get(SocialApiPaths.RELATIONSHIP, newUser())).andExpect(status().isUnauthorized());
    }

    private ResultActions relationship(UUID me, UUID other) throws Exception {
        return mockMvc.perform(get(SocialApiPaths.RELATIONSHIP, other).header(HttpHeaders.AUTHORIZATION, bearer(me)))
                .andExpect(status().isOk());
    }
}
