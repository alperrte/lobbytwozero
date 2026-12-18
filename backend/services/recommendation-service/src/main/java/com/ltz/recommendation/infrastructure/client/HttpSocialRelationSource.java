package com.ltz.recommendation.infrastructure.client;

import com.ltz.recommendation.application.port.PersonalizationSource.Actor;
import com.ltz.recommendation.application.port.SocialRelationSource;
import java.net.URI;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Social kullanıcı uçları (SOC-05/06/11): izleyicinin kendi token'ıyla, keyset sayfalı, en çok {@value #MAX_PAGES}
 * sayfa. Sayfa sınırı aşılırsa veya yanıt sözleşmeye uymazsa 503 döner; eksik liste sessizce kullanılmaz.
 */
@Component
public class HttpSocialRelationSource implements SocialRelationSource {
    static final int PAGE_SIZE = 50;
    static final int MAX_PAGES = 10;
    static final int MAX_CURSOR_LENGTH = 512;
    static final String BLOCKS_PATH = "/api/v1/social/blocks";
    static final String INCOMING_PATH = "/api/v1/social/friend-requests/incoming";
    static final String OUTGOING_PATH = "/api/v1/social/friend-requests/outgoing";
    private static final String PENDING = "PENDING";

    private final RecommendationHttpClient http;
    private final String socialUrl;

    public HttpSocialRelationSource(RecommendationHttpClient http, @Value("${SOCIAL_SERVICE_URL:}") String socialUrl) {
        this.http = http;
        this.socialUrl = socialUrl;
    }

    @Override
    public Set<UUID> blockedByViewer(Actor actor) {
        return collect(actor, BLOCKS_PATH, (item, viewer) -> peer(item.path("blockedUserId"), viewer));
    }

    @Override
    public Set<UUID> pendingRequestPeers(Actor actor) {
        // Gelen istekte karşı taraf gönderendir, giden istekte alıcıdır; izleyici her zaman diğer uçta olmalıdır.
        Set<UUID> peers = collect(actor, INCOMING_PATH, (item, viewer) -> request(item, "receiverId", "senderId", viewer));
        peers.addAll(collect(actor, OUTGOING_PATH, (item, viewer) -> request(item, "senderId", "receiverId", viewer)));
        return peers;
    }

    private Set<UUID> collect(Actor actor, String path, BiFunction<JsonNode, UUID, UUID> read) {
        Set<UUID> found = new HashSet<>();
        String cursor = null;
        for (int page = 0; page < MAX_PAGES; page++) {
            JsonNode reply = http.get(pageUri(path, cursor), actor.bearer());
            JsonNode items = reply.path("items");
            if (!items.isArray() || items.size() > PAGE_SIZE) throw RecommendationHttpClient.unavailable();
            for (JsonNode item : items) found.add(read.apply(item, actor.accountId()));
            JsonNode next = reply.path("nextCursor");
            if (next.isNull()) return found;
            cursor = cursor(next);
        }
        // Sınırdan uzun liste eksik okunmuş olur; engel/istek süzgeci eksik veriyle uygulanmaz.
        throw RecommendationHttpClient.unavailable();
    }

    private URI pageUri(String path, String cursor) {
        var uri = UriComponentsBuilder.fromUri(RecommendationHttpClient.origin(socialUrl)).path(path)
                .queryParam("limit", PAGE_SIZE);
        if (cursor == null) return uri.build().toUri();
        // Opak imleç şablon değişkeni olarak genişletilir; içindeki ayrılmış karakterler de kodlanır.
        return uri.queryParam("cursor", "{cursor}").encode().buildAndExpand(Map.of("cursor", cursor)).toUri();
    }

    private static String cursor(JsonNode value) {
        if (!value.isString() || value.asString().isBlank() || value.asString().length() > MAX_CURSOR_LENGTH
                || value.asString().chars().anyMatch(Character::isISOControl)) throw RecommendationHttpClient.unavailable();
        return value.asString();
    }

    private static UUID request(JsonNode item, String viewerField, String peerField, UUID viewer) {
        JsonNode status = item.path("status");
        if (!status.isString() || !PENDING.equals(status.asString())
                ||!viewer.equals(HttpPersonalizationSource.uuid(item.path(viewerField)))) throw RecommendationHttpClient.unavailable();
        return peer(item.path(peerField), viewer);
    }

    private static UUID peer(JsonNode value, UUID viewer) {
        UUID id = HttpPersonalizationSource.uuid(value);
        // Kendisiyle ilişki kaydı Social sözleşmesinde olamaz; gelirse kaynak bozuktur.
        if (id.equals(viewer)) throw RecommendationHttpClient.unavailable();
        return id;
    }
}
