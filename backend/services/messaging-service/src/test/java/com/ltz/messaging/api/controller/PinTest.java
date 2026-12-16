package com.ltz.messaging.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.ltz.messaging.IntegrationTestSupport;

/**
 * Sohbet sabitleme (kişiye özel, en fazla üç, listenin başında) ve mesaj sabitleme (sohbete ortak, en fazla üç, en eskisi
 * düşer; yalnız görebilen görür).
 */
class PinTest extends IntegrationTestSupport {

    @Test
    void sabitlenenSohbetYalnizSahibininListesindeBasaGelir() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID carol = newUser();
        UUID older = openDirectAndGetId(alice, bob);
        send(alice, older, "eski");
        UUID newer = openDirectAndGetId(alice, carol);
        send(alice, newer, "yeni");

        pinConversation(alice, older).andExpect(status().isNoContent());
        pinConversation(alice, older).andExpect(status().isNoContent());

        listConversations(alice, "?limit=1")
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(older.toString()))
                .andExpect(jsonPath("$.items[0].pinned").value(true))
                .andExpect(jsonPath("$.items[1].id").value(newer.toString()))
                .andExpect(jsonPath("$.items[1].pinned").value(false))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
        listConversations(bob, "").andExpect(jsonPath("$.items[0].pinned").value(false));

        unpinConversation(alice, older).andExpect(status().isNoContent());
        unpinConversation(alice, older).andExpect(status().isNoContent());
        listConversations(alice, "").andExpect(jsonPath("$.items[0].id").value(newer.toString()))
                .andExpect(jsonPath("$.items[1].pinned").value(false));
    }

    @Test
    void sabitSohbetSayfalamadaTekrarEtmez() throws Exception {
        UUID alice = newUser();
        UUID pinned = openDirectAndGetId(alice, newUser());
        send(alice, pinned, "sabit");
        UUID second = openDirectAndGetId(alice, newUser());
        send(alice, second, "ikinci");
        UUID third = openDirectAndGetId(alice, newUser());
        send(alice, third, "üçüncü");
        pinConversation(alice, pinned).andExpect(status().isNoContent());

        String page = listConversations(alice, "?limit=1")
                .andExpect(jsonPath("$.items[1].id").value(third.toString()))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(page, "$.nextCursor");

        listConversations(alice, "?limit=1&cursor=" + cursor)
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(second.toString()))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void dorduncuSohbetSabitlenemez() throws Exception {
        UUID alice = newUser();
        for (int i = 0; i < 3; i++) {
            pinConversation(alice, openDirectAndGetId(alice, newUser())).andExpect(status().isNoContent());
        }
        UUID fourth = openDirectAndGetId(alice, newUser());

        pinConversation(alice, fourth).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PINNED_CONVERSATION_LIMIT_REACHED"));
        pinConversation(newUser(), fourth).andExpect(status().isNotFound());
    }

    @Test
    void sabitListesiKiminNeZamanSabitlediginiSoyler() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID direct = openDirectAndGetId(alice, bob);
        UUID message = sendAndGetId(alice, direct, "kural 1");

        pinMessage(bob, direct, message).andExpect(status().isNoContent());

        mockMvc.perform(get(MessagingApiPaths.PINNED_MESSAGES, direct)
                        .header(HttpHeaders.AUTHORIZATION, bearer(alice)))
                .andExpect(jsonPath("$.marks[0].messageId").value(message.toString()))
                .andExpect(jsonPath("$.marks[0].pinnedBy").value(bob.toString()))
                .andExpect(jsonPath("$.marks[0].pinnedAt").isString());
    }

    @Test
    void mesajSabitlemeIkiTarafaOrtaktirVeCanliBildirilir() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID direct = openDirectAndGetId(alice, bob);
        UUID message = sendAndGetId(alice, direct, "Saat 9'da lobideyiz");
        MvcResult aliceStream = openStreamFor(alice);

        pinMessage(bob, direct, message).andExpect(status().isNoContent());
        pinMessage(bob, direct, message).andExpect(status().isNoContent());

        pins(alice, direct).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(message.toString()));
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(streamContent(aliceStream))
                .contains("event:pins").contains("\"conversationId\":\"" + direct + "\""));

        unpinMessage(alice, direct, message).andExpect(status().isNoContent());
        unpinMessage(alice, direct, message).andExpect(status().isNoContent());
        pins(bob, direct).andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void dorduncuMesajEnEskiSabitiDusurur() throws Exception {
        UUID alice = newUser();
        UUID direct = openDirectAndGetId(alice, newUser());
        UUID first = sendAndGetId(alice, direct, "bir");
        UUID second = sendAndGetId(alice, direct, "iki");
        UUID third = sendAndGetId(alice, direct, "üç");
        UUID fourth = sendAndGetId(alice, direct, "dört");
        for (UUID message : new UUID[] {first, second, third, fourth}) {
            pinMessage(alice, direct, message).andExpect(status().isNoContent());
        }

        pins(alice, direct).andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].id").value(fourth.toString()))
                .andExpect(jsonPath("$.items[2].id").value(second.toString()));
    }

    @Test
    void gorulemeyenSabitMesajListedeYokturVeSabitlenemez() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID carol = newUser();
        UUID dave = newUser();
        UUID group = createGroupAndGetId(alice, bob, carol);
        UUID message = sendAndGetId(alice, group, "Dave yokken");
        pinMessage(alice, group, message).andExpect(status().isNoContent());
        addMembers(alice, group, dave).andExpect(status().isOk());

        pins(dave, group).andExpect(jsonPath("$.items.length()").value(0));
        pinMessage(dave, group, message).andExpect(status().isNotFound());
        deleteMessage(bob, group, message, "me").andExpect(status().isNoContent());
        pins(bob, group).andExpect(jsonPath("$.items.length()").value(0));
        pins(carol, group).andExpect(jsonPath("$.items.length()").value(1));
        pins(newUser(), group).andExpect(status().isNotFound());
        pinMessage(newUser(), group, message).andExpect(status().isNotFound());
    }

    @Test
    void herkestenSilinenMesajSabitKalmaz() throws Exception {
        UUID alice = newUser();
        UUID direct = openDirectAndGetId(alice, newUser());
        UUID message = sendAndGetId(alice, direct, "silinecek");
        pinMessage(alice, direct, message).andExpect(status().isNoContent());

        deleteMessage(alice, direct, message, "everyone").andExpect(status().isNoContent());

        pins(alice, direct).andExpect(jsonPath("$.items.length()").value(0));
        pinMessage(alice, direct, message).andExpect(status().isUnprocessableContent());
    }

    @Test
    void hesapSilinirkenSabitKayitlarTemizlenir() throws Exception {
        UUID alice = newUser();
        UUID bob = newUser();
        UUID direct = openDirectAndGetId(alice, bob);
        UUID own = sendAndGetId(alice, direct, "alice'in");
        UUID others = sendAndGetId(bob, direct, "bob'un");
        pinMessage(bob, direct, own).andExpect(status().isNoContent());
        pinMessage(alice, direct, others).andExpect(status().isNoContent());
        pinConversation(alice, direct).andExpect(status().isNoContent());

        mockMvc.perform(delete(InternalApiPaths.ACCOUNT_ERASURE, alice)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceToken(alice, claims -> claims)))
                .andExpect(status().isNoContent());

        pins(bob, direct).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(others.toString()));
        assertThat(jdbc.queryForObject("select count(*) from messages where pinned_by = ?::uuid", Integer.class,
                alice.toString())).isZero();
    }

    private ResultActions pinConversation(UUID user, UUID conversationId) throws Exception {
        return mockMvc.perform(put(MessagingApiPaths.CONVERSATION_PIN, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions unpinConversation(UUID user, UUID conversationId) throws Exception {
        return mockMvc.perform(delete(MessagingApiPaths.CONVERSATION_PIN, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions pinMessage(UUID user, UUID conversationId, UUID messageId) throws Exception {
        return mockMvc.perform(put(MessagingApiPaths.MESSAGE_PIN, conversationId, messageId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions unpinMessage(UUID user, UUID conversationId, UUID messageId) throws Exception {
        return mockMvc.perform(delete(MessagingApiPaths.MESSAGE_PIN, conversationId, messageId)
                .header(HttpHeaders.AUTHORIZATION, bearer(user)));
    }

    private ResultActions pins(UUID viewer, UUID conversationId) throws Exception {
        return mockMvc.perform(get(MessagingApiPaths.PINNED_MESSAGES, conversationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(viewer)));
    }
}
