package com.ltz.game.infrastructure.client;

import com.ltz.game.domain.exception.ProviderException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SteamAchievementPayloadTest {
    @Test void mapsSchemaAndGlobalPercentageWithoutInventingMissingFields() throws Exception {
        var items = SteamAchievementPayload.schema(json("""
            {"game":{"availableGameStats":{"achievements":[
                {"name":"FIRST","displayName":"First","hidden":1,"description":"Spoiler",
                 "icon":"https://cdn.akamai.steamstatic.com/steamcommunity/public/images/apps/12/first.jpg"},
                {"name":"SECOND","displayName":"Second","hidden":0,"icon":"https://example.test/icon.png"}
            ]}}}
            """));
        var joined = SteamAchievementPayload.withPercentages(items, json("""
            {"achievementpercentages":{"achievements":[{"name":"FIRST","percent":"12.5"},{"name":"SECOND","percent":101}]}}
            """));
        assertEquals(2, joined.size());
        assertTrue(joined.getFirst().hidden());
        assertEquals(12.5, joined.getFirst().globalPercent());
        assertTrue(joined.getFirst().iconUrl().endsWith("/first.jpg"));
        var second = joined.getLast();
        assertNull(second.description());
        assertNull(second.iconUrl());
        assertNull(second.globalPercent());
    }

    @Test void separatesConfirmedEmptyFromAmbiguousOrInvalidResponses() throws Exception {
        assertTrue(SteamAchievementPayload.schema(json("""
            {"game":{"availableGameStats":{"achievements":[]}}}
            """)).isEmpty());
        JsonNode ambiguous = json("{}");
        assertThrows(ProviderException.class, () -> SteamAchievementPayload.schema(ambiguous));
        assertThrows(ProviderException.class, () -> SteamAchievementPayload.validateAppId("4294967296"));
    }

    private static JsonNode json(String content) throws Exception {
        return SteamAchievementPayload.read(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
    }
}
