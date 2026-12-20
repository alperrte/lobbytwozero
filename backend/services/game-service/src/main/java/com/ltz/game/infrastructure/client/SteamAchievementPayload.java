package com.ltz.game.infrastructure.client;

import com.ltz.game.application.port.GameProvider.Achievement;
import com.ltz.game.domain.exception.ProviderException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class SteamAchievementPayload {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int MAX_BYTES = 8_388_608;
    private static final int MAX_DEFINITIONS = 20_000;
    private static final Pattern DECIMAL_PERCENT = Pattern.compile("\\d{1,3}(?:[.]\\d{1,12})?");
    private static final Pattern APP_ID = Pattern.compile("[1-9]\\d{0,9}");
    private static final Set<String> IMAGE_HOSTS = Set.of("cdn.cloudflare.steamstatic.com",
            "cdn.akamai.steamstatic.com", "shared.akamai.steamstatic.com", "shared.fastly.steamstatic.com",
            "media.steampowered.com", "steamcdn-a.akamaihd.net", "avatars.steamstatic.com");

    private SteamAchievementPayload() { }

    static void validateAppId(String value) {
        if (!APP_ID.matcher(value).matches() || Long.parseLong(value) > 4_294_967_295L) {
            throw new ProviderException(ProviderException.INVALID_PROVIDER_REQUEST);
        }
    }

    static JsonNode read(InputStream input) throws IOException {
        byte[] body = input.readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) throw invalid();
        try {
            return JSON.readTree(body);
        } catch (tools.jackson.core.JacksonException _) {
            throw invalid();
        }
    }

    static List<Achievement> schema(JsonNode root) {
        if (root == null) throw invalid();
        var stats = root.path("game").path("availableGameStats");
        var rows = stats.path("achievements");
        if (rows.isMissingNode() && stats.path("stats").isArray()) return List.of();
        if (!rows.isArray() || rows.size() > MAX_DEFINITIONS) throw invalid();
        List<Achievement> result = new ArrayList<>(rows.size());
        Set<String> ids = new HashSet<>();
        for (JsonNode row : rows) result.add(definition(row, ids));
        return List.copyOf(result);
    }

    private static Achievement definition(JsonNode row, Set<String> ids) {
        String id = text(row, "name", 128);
        String title = text(row, "displayName", 120);
        if (id == null || title == null || !ids.add(id)) throw invalid();
        var hidden = row.path("hidden");
        if (!hidden.isIntegralNumber() || (hidden.asInt() != 0 && hidden.asInt() != 1)) throw invalid();
        return new Achievement(id, title, text(row, "description", 2000), image(row, "icon"),
                image(row, "icongray"), hidden.asInt() == 1, null);
    }

    static List<Achievement> withPercentages(List<Achievement> schema, JsonNode root) {
        if (root == null) return schema;
        var rows = root.path("achievementpercentages").path("achievements");
        if (!rows.isArray() || rows.size() > MAX_DEFINITIONS) return schema;
        var percentages = new HashMap<String, Double>();
        for (JsonNode row : rows) {
            String id = text(row, "name", 128);
            Double percent = percentage(row.path("percent"));
            if (id != null && percent != null) percentages.put(id, percent);
        }
        return schema.stream().map(item -> new Achievement(item.externalId(), item.title(), item.description(),
                item.iconUrl(), item.lockedIconUrl(), item.hidden(), percentages.get(item.externalId()), item.titleTr(), item.descriptionTr())).toList();
    }

    private static Double percentage(JsonNode node) {
        double value;
        if (node.isNumber()) {
            value = node.asDouble();
        } else if (node.isString() && DECIMAL_PERCENT.matcher(node.asString()).matches()) {
            value = Double.parseDouble(node.asString());
        } else {
            return null;
        }
        return value >= 0 && value <= 100 ? value : null;
    }

    static List<Achievement> withTurkish(List<Achievement> schema, List<Achievement> translations) {
        var translated = new HashMap<String, Achievement>();
        translations.forEach(item -> translated.put(item.externalId(), item));
        return schema.stream().map(item -> {
            Achievement match = translated.get(item.externalId());
            if (match == null) return item;
            return new Achievement(item.externalId(), item.title(), item.description(), item.iconUrl(), item.lockedIconUrl(),
                    item.hidden(), item.globalPercent(), match.title(), match.description());
        }).toList();
    }

    private static String text(JsonNode row, String field, int limit) {
        var value = row.path(field);
        if (!value.isString()) return null;
        String text = value.asString().strip();
        return text.isEmpty() || text.length() > limit || text.indexOf(0) >= 0 ? null : text;
    }

    private static String image(JsonNode row, String field) {
        String value = text(row, field, 512);
        if (value == null) return null;
        try {
            URI uri = URI.create(value);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && IMAGE_HOSTS.contains(uri.getHost())
                    && uri.getUserInfo() == null && uri.getPort() == -1 ? value : null;
        } catch (IllegalArgumentException _) {
            return null;
        }
    }

    private static ProviderException invalid() { return new ProviderException(ProviderException.INVALID_PROVIDER_RESPONSE); }
}
