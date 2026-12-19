package com.ltz.recommendation.infrastructure.client;

import com.ltz.recommendation.application.port.PersonalizationSource;
import com.ltz.recommendation.application.port.RecommendationAlgorithm;
import com.ltz.recommendation.domain.exception.RecommendationRequestException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

/**
 * User tercihleri, Auth hesap grant'i ve Game keşfi üzerinden kişisel aday havuzunu kurar; favori türü
 * yoksa kataloğa düşer.
 */
@Component
public class HttpPersonalizationSource implements PersonalizationSource {
    private static final String ITEMS = "items";
    /** Library sinyal sayfalama sözleşmesi: sayfa boyutu, en çok sayfa ve kabul edilen en büyük toplam kayıt. */
    static final int LIBRARY_PAGE_SIZE = 50;
    static final int LIBRARY_MAX_PAGES = 10;
    static final int LIBRARY_MAX_TOTAL = 500;
    /** Keşif tek sayfa ister; Game bu sayfada en çok bu kadar oyun döner. */
    private static final int DISCOVERY_PAGE_SIZE = 50;
    private static final int MAX_FAVORITE_GENRES = 10;
    private final RecommendationHttpClient http;
    private final RecommendationServiceTokenClient tokens;
    private final String userUrl;
    private final String gameUrl;
    private final String libraryUrl;

    public HttpPersonalizationSource(RecommendationHttpClient http, RecommendationServiceTokenClient tokens,
            @Value("${USER_SERVICE_URL:}") String userUrl, @Value("${GAME_SERVICE_URL:}") String gameUrl,
            @Value("${LIBRARY_SERVICE_URL:}") String libraryUrl) {
        this.http = http;
        this.tokens = tokens;
        this.userUrl = userUrl;
        this.gameUrl = gameUrl;
        this.libraryUrl = libraryUrl;
    }

    @Override
    public void requireConsent(Actor actor) {
        var reply = http.get(RecommendationHttpClient.origin(userUrl).resolve("/api/v1/user/me/consents"), actor.bearer());
        if (!reply.path("recommendation").isBoolean()) throw RecommendationHttpClient.unavailable();
        if (!reply.path("recommendation").asBoolean()) throw new RecommendationRequestException(403, "CONSENT_REQUIRED");
        // Hesaba bağlı mevcut grant Auth'ta hesabın ACTIVE olduğunu doğrular; oturum introspection'ı değildir.
        tokens.libraryToken(actor.accountId());
    }

    @Override
    public List<Match> candidates(Actor actor, Filters filters) {
        List<String> genres = preferredGenres(actor);
        // Favori tür yoksa kişiselleştirme yapılamaz; kataloğun popülerlik sırası kullanılır (kullanıcının kütüphanesi hariç).
        if (!genres.isEmpty()) return personalizedMatches(actor, filters, genres);
        Set<UUID> excluded = library(actor);
        List<UUID> games = discovery(actor, filters, filters.genre(), true).stream()
                .distinct().filter(id -> !excluded.contains(id)).toList();
        return IntStream.range(0, games.size())
                .mapToObj(index -> new Match(games.get(index), RecommendationAlgorithm.SCORE_SCALE - index, List.of())).toList();
    }

    private List<String> preferredGenres(Actor actor) {
        var profile = http.get(RecommendationHttpClient.origin(userUrl).resolve("/api/v1/user/me"), actor.bearer());
        if (!actor.accountId().equals(uuid(profile.path("userId")))) throw RecommendationHttpClient.unavailable();
        return strings(profile.path("favoriteGenres"));
    }

    private List<Match> personalizedMatches(Actor actor, Filters filters, List<String> genres) {
        if (filters.genre() != null) genres = genres.stream().filter(filters.genre()::equals).toList();
        if (genres.isEmpty()) return List.of();
        Set<UUID> excluded = library(actor);
        Map<UUID, Set<String>> matches = new HashMap<>();
        for (String genre : genres) {
            for (UUID id : discovery(actor, filters, genre, false)) {
                if (!excluded.contains(id)) matches.computeIfAbsent(id, ignored -> new LinkedHashSet<>()).add(genre);
            }
        }
        List<Match> result = new ArrayList<>();
        for (var entry : matches.entrySet()) {
            result.add(new Match(entry.getKey(), entry.getValue().size() * RecommendationAlgorithm.SCORE_SCALE / genres.size(),
                    entry.getValue().stream().sorted().toList()));
        }
        return List.copyOf(result);
    }

    private List<UUID> discovery(Actor actor, Filters filters, String genre, boolean catalogOrder) {
        var uri = UriComponentsBuilder.fromUri(RecommendationHttpClient.origin(gameUrl))
                .path("/api/v1/game/games").queryParam("page", 0).queryParam("size", DISCOVERY_PAGE_SIZE)
                .queryParam("sort", catalogOrder ? "POPULARITY" : "TITLE")
                .queryParam("direction", catalogOrder ? "DESC" : "ASC");
        if (genre != null) uri.queryParam("genre", genre);
        if (filters.platform() != null) uri.queryParam("platform", filters.platform());
        return discoveryIds(http.get(uri.build().encode().toUri(), actor.bearer()));
    }

    private static List<UUID> discoveryIds(JsonNode reply) {
        JsonNode items = reply.path(ITEMS);
        if (!items.isArray() || items.size() > DISCOVERY_PAGE_SIZE || !reply.path("page").isIntegralNumber()
                || reply.path("page").asInt(-1) != 0 || !reply.path("includeAdultApplied").isBoolean()
                || reply.path("includeAdultApplied").asBoolean()) throw RecommendationHttpClient.unavailable();
        List<UUID> ids = new ArrayList<>();
        for (JsonNode item : items) {
            JsonNode game = item.path("game");
            UUID id = uuid(game.path("gameId"));
            // Tür/platform kanıtı sorgu üyeliğidir (Game filtreyi kendisi uygular); yetişkin durumu bilinmeyen oyun asla önerilmez.
            if ("MAIN_GAME".equals(game.path("gameType").asString()) && item.path("adult").isBoolean()
                    && !item.path("adult").asBoolean()) ids.add(id);
        }
        return ids;
    }

    private Set<UUID> library(Actor actor) {
        String bearer = tokens.libraryToken(actor.accountId());
        Set<UUID> excluded = new HashSet<>();
        Set<UUID> seen = new HashSet<>();
        long total = Long.MAX_VALUE;
        for (int page = 0; page < LIBRARY_MAX_PAGES && page * (long) LIBRARY_PAGE_SIZE < total; page++) {
            URI uri = UriComponentsBuilder.fromUri(RecommendationHttpClient.origin(libraryUrl))
                    .path("/internal/v1/library/users/{id}/recommendation-signals")
                    .queryParam("page", page).queryParam("size", LIBRARY_PAGE_SIZE).buildAndExpand(actor.accountId()).toUri();
            var reply = http.get(uri, bearer);
            total = validateLibraryPage(reply, page, total);
            addLibraryExclusions(reply.path(ITEMS), seen, excluded);
        }
        return excluded;
    }

    static long validateLibraryPage(JsonNode reply, int page, long previousTotal) {
        var items = reply.path(ITEMS);
        long total = reply.path("totalElements").asLong(-1);
        if (!items.isArray() || !reply.path("totalElements").isIntegralNumber()
                || !reply.path("page").isIntegralNumber() || !reply.path("size").isIntegralNumber()
                || total < 0 || total > LIBRARY_MAX_TOTAL || reply.path("page").asInt(-1) != page
                || reply.path("size").asInt(-1) != LIBRARY_PAGE_SIZE) {
            throw RecommendationHttpClient.unavailable();
        }
        if ((page > 0 && total != previousTotal) || items.size() != Math.clamp(total - page * (long) LIBRARY_PAGE_SIZE, 0, LIBRARY_PAGE_SIZE)) {
            throw RecommendationHttpClient.unavailable();
        }
        return total;
    }

    private static void addLibraryExclusions(JsonNode items, Set<UUID> seen, Set<UUID> excluded) {
        for (var item : items) {
            if (!item.path("favorite").isBoolean() || !item.path("completed").isBoolean()) throw RecommendationHttpClient.unavailable();
            UUID id = uuid(item.path("gameId"));
            if (!seen.add(id)) throw RecommendationHttpClient.unavailable();
            if (item.path("favorite").asBoolean() || item.path("completed").asBoolean()) excluded.add(id);
        }
    }

    static UUID uuid(JsonNode value) {
        if (!value.isString()) throw RecommendationHttpClient.unavailable();
        try {
            UUID id = UUID.fromString(value.asString());
            if (!id.toString().equalsIgnoreCase(value.asString())) throw RecommendationHttpClient.unavailable();
            return id;
        } catch (IllegalArgumentException _) { throw RecommendationHttpClient.unavailable(); }
    }

    private static List<String> strings(JsonNode value) {
        if (!value.isArray() || value.size() > MAX_FAVORITE_GENRES) throw RecommendationHttpClient.unavailable();
        List<String> values = new ArrayList<>();
        for (var item : value) {
            if (!item.isString() || item.asString().isBlank() || item.asString().length() > Filters.MAX_TEXT_LENGTH
                    || item.asString().chars().anyMatch(Character::isISOControl)) throw RecommendationHttpClient.unavailable();
            values.add(item.asString());
        }
        return values.stream().distinct().sorted().toList();
    }
}
