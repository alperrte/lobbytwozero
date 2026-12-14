package com.ltz.messaging.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.messaging.IntegrationTestSupport;

/** Çevrimiçi durumu ve "yazıyor" sinyali: yalnız sohbetin üyeleri görür, engel varsa hiç görünmez. */
class PresenceTest extends IntegrationTestSupport {

    private final UUID me = newUser();
    private final UUID friend = newUser();

    private ResultActions presence(UUID viewer, UUID conversationId) throws Exception {
        return mockMvc.perform(get(MessagingApiPaths.PRESENCE, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(viewer)));
    }

    private ResultActions typing(UUID actor, UUID conversationId) throws Exception {
        return mockMvc.perform(post(MessagingApiPaths.TYPING, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor)));
    }

    @Test
    void theOtherMemberIsOnlineOnlyAfterUsingTheSite() throws Exception {
        UUID chat = openDirectAndGetId(me, friend);

        presence(me, chat).andExpect(status().isOk()).andExpect(jsonPath("$.online.length()").value(0));
        unreadTotal(friend).andExpect(status().isOk());

        presence(me, chat).andExpect(jsonPath("$.online[0]").value(friend.toString()));
        presence(newUser(), chat).andExpect(status().isNotFound());
    }

    @Test
    void blockedPeopleSeeNeitherPresenceNorTyping() throws Exception {
        UUID chat = openDirectAndGetId(me, friend);
        unreadTotal(friend);
        MvcResult stream = openStreamFor(friend);
        blocks.block(friend, me);

        presence(me, chat).andExpect(jsonPath("$.online.length()").value(0));
        typing(me, chat).andExpect(status().isNoContent());
        blocks.unblock(friend, me);
        blocks.setUnavailable(true);
        presence(me, chat).andExpect(status().isOk()).andExpect(jsonPath("$.online.length()").value(0));
        typing(me, chat).andExpect(status().isNoContent());
        blocks.setUnavailable(false);
        send(me, chat, "isaret");

        await().atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertThat(streamContent(stream)).contains("isaret"));
        assertThat(streamContent(stream)).doesNotContain("event:typing");
    }

    @Test
    void typingReachesTheOtherMembersButNotTheTypist() throws Exception {
        UUID third = newUser();
        UUID group = createGroupAndGetId(me, friend, third);
        MvcResult mine = openStreamFor(me);
        MvcResult theirs = openStreamFor(friend);

        typing(me, group).andExpect(status().isNoContent());

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(streamContent(theirs))
                .contains("event:typing").contains(me.toString()).contains(group.toString()));
        assertThat(streamContent(mine)).doesNotContain("event:typing");
        typing(newUser(), group).andExpect(status().isNotFound());
    }

    @Test
    void typingSignalsAreRateLimited() throws Exception {
        UUID chat = openDirectAndGetId(me, friend);
        jdbc.update("delete from rate_limit_windows where bucket = 'typing'");

        int refused = 0;
        for (int attempt = 0; attempt < 90; attempt++) {
            if (typing(me, chat).andReturn().getResponse().getStatus() == 429) {
                refused++;
            }
        }

        assertThat(refused).isPositive();
    }
}
