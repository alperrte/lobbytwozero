package com.ltz.hardware.infrastructure.client;

import com.ltz.hardware.application.port.HardwareReviewAudiencePolicy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Değerlendirme yazarlarının görünürlüğünü User servisinden ({@code POST /internal/v1/privacy/decisions})
 * toplu sorar. REVIEW_AUTHOR profil HARDWARE ayarından bağımsızdır; eksik tek karar bütün dış izni
 * kapatır (fail closed).
 */
@Component
public class UserServiceReviewAudiencePolicy implements HardwareReviewAudiencePolicy {
    /** Tek istekte sorulan en çok yazar sayısı; User servisinin toplu karar sınırıdır. */
    private static final int BATCH_SIZE = 100;
    private static final String DECISIONS_PATH = "/internal/v1/privacy/decisions";
    private static final String OWNER_ID = "ownerId";
    private static final String ALLOWED = "allowed";
    private static final String SETTING = "setting";
    private final HardwareClientProperties properties;
    private final HardwareServiceTokenClient tokens;
    private final HardwareHttpClient http;
    private final ObjectMapper mapper;

    public UserServiceReviewAudiencePolicy(HardwareClientProperties properties, HardwareServiceTokenClient tokens,
            HardwareHttpClient http, ObjectMapper mapper) {
        this.properties = properties;
        this.tokens = tokens;
        this.http = http;
        this.mapper = mapper;
    }

    /** Yazarları sıralı gruplara bölüp sorar; reddedilenleri döner, herhangi bir hata tüm izni kapatır. */
    @Override
    public Decision evaluate(UUID viewerId, Set<UUID> authors) {
        if (viewerId == null || authors == null || authors.size() > MAX_AUTHORS
                || authors.stream().anyMatch(Objects::isNull)) {
            return Decision.denyOthers();
        }
        if (authors.isEmpty()) return Decision.denyOthers();
        try {
            var ordered = new ArrayList<>(authors);
            ordered.sort(UUID::compareTo);
            var denied = new HashSet<UUID>();
            for (int offset = 0; offset < ordered.size(); offset += BATCH_SIZE) {
                var batch = ordered.subList(offset, Math.min(offset + BATCH_SIZE, ordered.size()));
                var request = Map.of("viewerId", viewerId, "field", "REVIEW_AUTHOR", "ownerIds", batch);
                JsonNode root = mapper.readTree(http.post(properties.userServiceUrl().resolve(DECISIONS_PATH),
                        request, tokens.userToken()));
                if (!collect(root, batch, denied)) return Decision.denyOthers();
            }
            return new Decision(true, denied);
        } catch (RuntimeException _) {
            return Decision.denyOthers();
        }
    }

    /**
     * Bir toplu yanıtı doğrular ve reddedilen yazarları {@code denied}'a ekler. Her yazar için tam
     * bir karar gelmelidir; ayar PUBLIC ya da (PRIVATE ve izin yok) dışındaysa yanıt güvenilmez
     * sayılır.
     */
    private static boolean collect(JsonNode root, List<UUID> batch, Set<UUID> denied) {
        JsonNode decisions = root == null ? null : root.get("decisions");
        if (decisions == null || !decisions.isArray() || decisions.size() != batch.size()) return false;
        var remaining = new HashSet<>(batch);
        for (JsonNode item : decisions) {
            if (!typed(item)) return false;
            String owner = item.get(OWNER_ID).asString();
            boolean allowed = item.get(ALLOWED).asBoolean();
            String setting = item.get(SETTING).asString();
            UUID id = UUID.fromString(owner);
            if (!id.toString().equalsIgnoreCase(owner) || !remaining.remove(id)) return false;
            // User kaynağı pasif hesap için PRIVATE döndürür; PUBLIC dışı izin asla kabul edilmez.
            if (!"PUBLIC".equals(setting) && !("PRIVATE".equals(setting) && !allowed)) return false;
            if (!allowed) denied.add(id);
        }
        return remaining.isEmpty();
    }

    /** Karar nesnesinin alan türlerini denetler. */
    private static boolean typed(JsonNode item) {
        JsonNode owner = item.get(OWNER_ID);
        JsonNode allowed = item.get(ALLOWED);
        JsonNode friends = item.get("friends");
        JsonNode setting = item.get(SETTING);
        return owner != null && owner.isString() && allowed != null && allowed.isBoolean()
                && friends != null && friends.isBoolean() && setting != null && setting.isString();
    }
}
