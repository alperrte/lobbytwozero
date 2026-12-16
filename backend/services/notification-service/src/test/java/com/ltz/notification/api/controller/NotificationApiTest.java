package com.ltz.notification.api.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import com.jayway.jsonpath.JsonPath;
import com.ltz.notification.IntegrationTestSupport;

class NotificationApiTest extends IntegrationTestSupport {

    private final UUID sender = UUID.randomUUID();
    private final UUID recipient = UUID.randomUUID();

    @Test
    void listIsNewestFirstAndPaged() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        deliver(first, sender, recipient);
        deliver(second, sender, recipient);
        deliver(third, sender, recipient);

        String page = body(list(recipient, "?limit=2")
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].subjectId").value(third.toString()))
                .andExpect(jsonPath("$.items[1].subjectId").value(second.toString())));
        String cursor = JsonPath.read(page, "$.nextCursor");

        list(recipient, "?limit=2&cursor=" + cursor)
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].subjectId").value(first.toString()))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void unreadFilterHidesReadOnes() throws Exception {
        UUID read = UUID.randomUUID();
        UUID unread = UUID.randomUUID();
        deliver(read, sender, recipient);
        deliver(unread, sender, recipient);

        markAllRead(recipient, "?subjectId=" + read).andExpect(status().isNoContent());

        list(recipient, "?unread=true").andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].subjectId").value(unread.toString()));
        list(recipient, "").andExpect(jsonPath("$.items.length()").value(2));
        unreadCount(recipient).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void onlyTheOwnerCanMarkANotificationRead() throws Exception {
        deliver(UUID.randomUUID(), sender, recipient);
        String id = JsonPath.read(body(list(recipient, "")), "$.items[0].id");

        markRead(sender, id).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_NOT_FOUND"));
        unreadCount(recipient).andExpect(jsonPath("$.count").value(1));

        markRead(recipient, id).andExpect(status().isNoContent());
        markRead(recipient, id).andExpect(status().isNoContent());
        unreadCount(recipient).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void invalidPagingIsRejected() throws Exception {
        list(recipient, "?limit=0").andExpect(status().isBadRequest());
        list(recipient, "?limit=51").andExpect(status().isBadRequest());
        list(recipient, "?cursor=abc").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
    }

    @Test
    void userEndpointsNeedAUserToken() throws Exception {
        mockMvc.perform(get(API)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(API).header(HttpHeaders.AUTHORIZATION,
                        serviceBearer("messaging-service", "events:ingest", UnaryOperator.identity())))
                .andExpect(status().isUnauthorized());
    }
}
