package com.ltz.messaging.api.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;

import com.ltz.messaging.IntegrationTestSupport;
import com.ltz.messaging.application.port.FriendCheckPort;
import com.ltz.messaging.application.port.FriendCheckUnavailableException;

/** Arkadaş listesindeki çevrimiçi durumu: yalnız arkadaşlar görünür; arkadaşlık bilinemiyorsa hiçbir şey söylenmez. */
class FriendPresenceTest extends IntegrationTestSupport {

    private final UUID me = newUser();
    private final UUID friend = newUser();
    private final UUID stranger = newUser();

    @MockitoBean
    private FriendCheckPort friends;

    private ResultActions online(String ids) throws Exception {
        return mockMvc.perform(get("/api/v1/messaging/presence?userIds=" + ids)
                .header(HttpHeaders.AUTHORIZATION, bearer(me)));
    }

    @Test
    void onlyFriendsWhoUseTheSiteAreOnline() throws Exception {
        UUID away = newUser();
        unreadTotal(friend);
        unreadTotal(stranger);
        when(friends.friendsAmong(any(), anyCollection())).thenReturn(Set.of(friend, away));

        online(friend + "," + stranger + "," + away).andExpect(status().isOk())
                .andExpect(jsonPath("$.online.length()").value(1))
                .andExpect(jsonPath("$.online[0]").value(friend.toString()));
    }

    @Test
    void unknownFriendshipIsAnErrorNotOffline() throws Exception {
        unreadTotal(friend);
        when(friends.friendsAmong(any(), anyCollection()))
                .thenThrow(new FriendCheckUnavailableException("down", new IllegalStateException()));

        online(friend.toString()).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PRESENCE_UNAVAILABLE"));
    }

    @Test
    void atMostFiftyPeopleCanBeAsked() throws Exception {
        String many = java.util.stream.Stream.generate(() -> UUID.randomUUID().toString()).limit(51)
                .collect(java.util.stream.Collectors.joining(","));

        online(many).andExpect(status().isBadRequest());
    }
}
