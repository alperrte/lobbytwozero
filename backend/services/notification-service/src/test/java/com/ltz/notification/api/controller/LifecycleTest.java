package com.ltz.notification.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.ltz.notification.IntegrationTestSupport;
import com.ltz.notification.application.service.NotificationCleanupJob;

/** Hesap silme (D4) ve saklama süresi. */
class LifecycleTest extends IntegrationTestSupport {

    @Autowired
    private NotificationCleanupJob cleanup;

    private static String authToken(UUID account) {
        return serviceBearer("auth-service", "account:erase",
                claims -> claims.claim("account_id", account.toString()));
    }

    @Test
    void erasureRemovesTheAccountAsRecipientAndActorAndIgnoresLateEvents() throws Exception {
        UUID erased = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        deliver(UUID.randomUUID(), friend, erased);
        deliver(UUID.randomUUID(), erased, friend);

        erase(authToken(erased), erased).andExpect(status().isNoContent());
        erase(authToken(erased), erased).andExpect(status().isNoContent());
        deliver(UUID.randomUUID(), friend, erased);
        deliver(UUID.randomUUID(), erased, friend);

        list(erased, "").andExpect(jsonPath("$.items.length()").value(0));
        list(friend, "").andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void onlyAuthCanEraseAndOnlyTheBoundAccount() throws Exception {
        UUID account = UUID.randomUUID();

        erase(serviceBearer("messaging-service", "account:erase",
                claims -> claims.claim("account_id", account.toString())), account).andExpect(status().isForbidden());
        erase(authToken(UUID.randomUUID()), account).andExpect(status().isForbidden());
        erase(serviceBearer("auth-service", "events:ingest", UnaryOperator.identity()), account)
                .andExpect(status().isForbidden());
    }

    @Test
    void oldNotificationsAndEventKeysAreDeleted() throws Exception {
        UUID recipient = UUID.randomUUID();
        deliver(UUID.randomUUID(), UUID.randomUUID(), recipient);
        jdbc.update("update notifications set updated_at = updated_at - interval '31 days' where user_id = ?",
                recipient);
        jdbc.update("update inbox_events set processed_at = processed_at - interval '31 days'");

        cleanup.run();

        unreadCount(recipient).andExpect(jsonPath("$.count").value(0));
        assertThat(jdbc.queryForObject("select count(*) from inbox_events", Integer.class)).isZero();
    }
}
