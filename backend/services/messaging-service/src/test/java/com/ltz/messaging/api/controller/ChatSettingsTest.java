package com.ltz.messaging.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.messaging.IntegrationTestSupport;

/**
 * Sohbet ayarları: sessize alma, sohbeti kendi listesinden silme, medya galerisi ve sohbette arama. Hepsi yalnız isteyen
 * üyenin görünümünü etkiler ve görünürlük kurallarına (katılma/silme sonrası, benden silinen, herkesten silinen) uyar.
 */
class ChatSettingsTest extends IntegrationTestSupport {

    @Test
    void sessizSohbetToplamOkunmamisaSayilmazVeBildirimAlicisiOlmaz() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID direct = openDirectAndGetId(alice, bob);

        mute(alice, direct).andExpect(status().isNoContent());
        mute(alice, direct).andExpect(status().isNoContent());
        send(bob, direct, "sessizde misin");

        unreadTotal(alice).andExpect(jsonPath("$.unreadCount").value(0));
        listConversations(alice, "")
                .andExpect(jsonPath("$.items[0].muted").value(true))
                .andExpect(jsonPath("$.items[0].unreadCount").value(1));
        listConversations(bob, "").andExpect(jsonPath("$.items[0].muted").value(false));
        getConversation(alice, direct).andExpect(jsonPath("$.muted").value(true));
        assertThat(recipientCount(alice)).isZero();

        unmute(alice, direct).andExpect(status().isNoContent());
        unreadTotal(alice).andExpect(jsonPath("$.unreadCount").value(1));
        send(bob, direct, "şimdi");
        assertThat(recipientCount(alice)).isEqualTo(1);
        mute(newUser(), direct).andExpect(status().isNotFound());
    }

    @Test
    void silinenSohbetYalnizSilenindeKaybolurYeniMesajlaBosGecmisleDoner() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID direct = openDirectAndGetId(alice, bob);
        send(bob, direct, "eski mesaj");
        pinConversation(alice, direct);

        clearConversation(alice, direct).andExpect(status().isNoContent());

        listConversations(alice, "").andExpect(jsonPath("$.items.length()").value(0));
        history(alice, direct, "").andExpect(jsonPath("$.items.length()").value(0));
        unreadTotal(alice).andExpect(jsonPath("$.unreadCount").value(0));
        listConversations(bob, "").andExpect(jsonPath("$.items.length()").value(1));
        history(bob, direct, "").andExpect(jsonPath("$.items.length()").value(1));

        send(bob, direct, "yeni mesaj");

        listConversations(alice, "")
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].pinned").value(false))
                .andExpect(jsonPath("$.items[0].unreadCount").value(1));
        history(alice, direct, "")
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].body").value("yeni mesaj"));
        clearConversation(newUser(), direct).andExpect(status().isNotFound());
    }

    @Test
    void medyaGalerisiYalnizGorunurGorselGifVeSesiYenidenEskiyeVerir() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID direct = openDirectAndGetId(alice, bob);
        send(alice, direct, "yazı medya değildir");
        gifs.publish("l0MYt5jPR6QX5pnqM", "bir");
        gifs.publish("3o7TKSjRrfIPjeiVyM", "iki");
        gifs.publish("26BRv0ThflsHCqDrG", "üç");
        sendGif(bob, direct, "l0MYt5jPR6QX5pnqM", null).andExpect(status().isCreated());
        UUID removed = idOf(sendGif(bob, direct, "3o7TKSjRrfIPjeiVyM", null));
        deleteMessage(bob, direct, removed, "everyone").andExpect(status().is2xxSuccessful());
        sendGif(alice, direct, "26BRv0ThflsHCqDrG", null).andExpect(status().isCreated());

        media(bob, direct, "?limit=1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("GIF"))
                .andExpect(jsonPath("$.items[0].seq").value(4))
                .andExpect(jsonPath("$.hasMore").value(true));
        media(bob, direct, "?before=4")
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].seq").value(2))
                .andExpect(jsonPath("$.hasMore").value(false));

        media(bob, direct, "?type=GIF").andExpect(jsonPath("$.items.length()").value(2));
        media(bob, direct, "?type=VOICE").andExpect(jsonPath("$.items.length()").value(0));
        media(bob, direct, "?type=TEXT").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MEDIA_TYPE"));

        clearConversation(bob, direct);
        media(bob, direct, "").andExpect(jsonPath("$.items.length()").value(0));
        media(newUser(), direct, "").andExpect(status().isNotFound());
    }

    @Test
    void aramaGorunenMetinleriBuyukKucukHarfAyirmadanBulur() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID direct = openDirectAndGetId(alice, bob);
        send(alice, direct, "Akşam Lobide buluşalım");
        UUID mine = sendAndGetId(bob, direct, "lobi kuruldu");
        send(bob, direct, "%100 hazırım");

        search(alice, direct, "lobi")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].body").value("lobi kuruldu"));
        // LIKE joker karakterleri düz metin sayılır.
        search(alice, direct, "%1").andExpect(jsonPath("$.items.length()").value(1));
        search(alice, direct, "_").andExpect(status().isBadRequest());

        deleteMessage(alice, direct, mine, "me").andExpect(status().is2xxSuccessful());
        search(alice, direct, "lobi").andExpect(jsonPath("$.items.length()").value(1));
        search(newUser(), direct, "lobi").andExpect(status().isNotFound());
    }

    private int recipientCount(UUID user) {
        return jdbc.queryForObject("select count(*) from outbox_events "
                + "where payload->'recipientIds' @> jsonb_build_array(?::text)", Integer.class, user.toString());
    }

    private ResultActions mute(UUID user, UUID conversationId) throws Exception {
        return mockMvc.perform(put(MessagingApiPaths.CONVERSATION_MUTE, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions unmute(UUID user, UUID conversationId) throws Exception {
        return mockMvc.perform(delete(MessagingApiPaths.CONVERSATION_MUTE, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions pinConversation(UUID user, UUID conversationId) throws Exception {
        return mockMvc.perform(put(MessagingApiPaths.CONVERSATION_PIN, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions clearConversation(UUID user, UUID conversationId) throws Exception {
        return mockMvc.perform(delete(MessagingApiPaths.CONVERSATION, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions media(UUID viewer, UUID conversationId, String query) throws Exception {
        return mockMvc.perform(get(MessagingApiPaths.MEDIA + query, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(viewer)));
    }

    private ResultActions search(UUID viewer, UUID conversationId, String text) throws Exception {
        return mockMvc.perform(get(MessagingApiPaths.MESSAGE_SEARCH, conversationId)
                .param("q", text)
                .header(HttpHeaders.AUTHORIZATION, bearer(viewer)));
    }
}
