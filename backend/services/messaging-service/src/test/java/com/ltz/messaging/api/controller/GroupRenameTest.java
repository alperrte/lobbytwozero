package com.ltz.messaging.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.messaging.IntegrationTestSupport;

/** Grup adı değiştirme: yalnız sahip ve yönetici; üyelere canlı "conversation" olayı gider. */
class GroupRenameTest extends IntegrationTestSupport {

    private final UUID owner = newUser();
    private final UUID member = newUser();

    private ResultActions rename(UUID actor, UUID conversationId, String title) throws Exception {
        return mockMvc.perform(put(MessagingApiPaths.CONVERSATION_TITLE, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"%s\"}".formatted(title)));
    }

    @Test
    void ownerRenamesAndEveryoneSeesTheTrimmedName() throws Exception {
        UUID group = createGroupAndGetId(owner, member);
        MvcResult stream = openStreamFor(member);

        rename(owner, group, "  Gece Takımı  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Gece Takımı"));

        getConversation(member, group).andExpect(jsonPath("$.title").value("Gece Takımı"));
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(streamContent(stream))
                .contains("event:conversation").contains(group.toString()));
    }

    @Test
    void onlyManagersCanRename() throws Exception {
        UUID group = createGroupAndGetId(owner, member);

        rename(member, group, "Yeni").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_GROUP_ROLE"));
        rename(newUser(), group, "Yeni").andExpect(status().isNotFound());

        changeRole(owner, group, member, "ADMIN").andExpect(status().isOk());
        rename(member, group, "Yeni").andExpect(status().isOk());
    }

    @Test
    void invalidNamesAndDirectChatsAreRejected() throws Exception {
        UUID group = createGroupAndGetId(owner, member);
        UUID direct = openDirectAndGetId(owner, member);

        rename(owner, group, "   ").andExpect(status().isBadRequest());
        rename(owner, group, "a".repeat(101)).andExpect(status().isBadRequest());
        rename(owner, group, "satır\\nsonu").andExpect(status().isBadRequest());
        rename(owner, direct, "Ad").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GROUP_CONVERSATION_REQUIRED"));
    }
}
