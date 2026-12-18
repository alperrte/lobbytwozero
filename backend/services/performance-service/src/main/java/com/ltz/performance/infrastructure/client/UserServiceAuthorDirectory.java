package com.ltz.performance.infrastructure.client;

import com.ltz.performance.application.port.AuthorDirectory;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * User Service toplu profil kartı ({@code POST /api/v1/user/profiles/batch}) üzerinden yazar görünürlüğü. Çağıranın
 * kendi Bearer'ı iletilir; böylece User engel ilişkisini izleyiciye göre uygular. User olmayan, yasaklı, devre dışı ve
 * izleyiciyle engelli hesapları sessizce atlar; yanıtta bulunmayan yazar görünmez sayılır. 200 dışı yanıt, zaman aşımı
 * veya bozuk gövde kapalı başarısızlıktır: o gruptaki hiçbir yazar görünür sayılmaz. User sözleşmesi istek başına en
 * çok 50 kimlik kabul eder; daha fazlası 50'şerlik gruplarla sorulur.
 */
@Component
public class UserServiceAuthorDirectory implements AuthorDirectory {
    /** User toplu kart ucunun istek başına kimlik sınırı. */
    static final int BATCH_LIMIT = 50;
    private static final String BEARER_PREFIX = "Bearer ";

    private final BoundedJsonClient client;
    private final PerformanceClientProperties properties;
    private final ObjectMapper mapper;

    public UserServiceAuthorDirectory(PerformanceClientProperties properties, ObjectMapper mapper) {
        this.client = new BoundedJsonClient(properties.connectTimeout(), properties.readTimeout());
        this.properties = properties;
        this.mapper = mapper;
    }

    @Override
    public Set<UUID> visibleAuthors(String authorization, Collection<UUID> authorIds) {
        var unique = new ArrayList<>(new LinkedHashSet<>(authorIds));
        unique.removeIf(Objects::isNull);
        if (unique.isEmpty()) return Set.of();
        // Geçersiz Authorization User'da 401 olur; tahmin etmek yerine kimseyi görünür saymayız.
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) return Set.of();
        var visible = new HashSet<UUID>();
        for (int from = 0; from < unique.size(); from += BATCH_LIMIT) {
            visible.addAll(lookup(authorization, unique.subList(from, Math.min(from + BATCH_LIMIT, unique.size()))));
        }
        return Set.copyOf(visible);
    }

    private Set<UUID> lookup(String authorization, List<UUID> chunk) {
        try {
            var reply = client.post(properties.userProfilesBatchUri(), Map.of("userIds", chunk), authorization);
            if (reply.status() != 200) return Set.of();
            JsonNode items = mapper.readTree(reply.body()).path("items");
            if (!items.isArray()) return Set.of();
            var asked = Set.copyOf(chunk);
            var visible = new HashSet<UUID>();
            for (JsonNode item : items) {
                var id = item.path("userId");
                if (!id.isString()) continue;
                var userId = UUID.fromString(id.asString());
                // User'ın sorulmamış bir kimlik döndürmesi beklenmez; dönerse yok sayılır.
                if (asked.contains(userId)) visible.add(userId);
            }
            return visible;
        } catch (RestClientException | JacksonException | IllegalArgumentException | UncheckedIOException _) {
            return Set.of();
        }
    }
}
