package com.ltz.performance.infrastructure.persistence.repository;

import com.ltz.performance.application.port.HardwareSnapshot;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Yayımlanmış deneyimlerin keşif sorgusu. Yalnız PUBLISHED satırlar okunur; user_id ve hardware_profile_id
 * seçilmez (yalnız "benimki mi" bayrağı hesaplanır). Benzerlik sırası: aynı GPU > aynı CPU > aynı RAM, ardından
 * en yeni. SQL parçaları sabittir; kullanıcı girdisi yalnız bağlı parametredir.
 */
@Repository
public class PerformanceExperienceDiscovery {
    /** Bir keşif satırı; benzerlik bayrakları katalog ürün kimliklerinden gelir. */
    public record Row(UUID id, UUID gameId, String gameTitle, String cpuName, String gpuName, Integer ramGb,
            String resolution, String graphicsPreset, double avgFps, String note, Instant publishedAt,
            boolean sameCpu, boolean sameGpu, boolean sameRam, boolean mine) { }

    public record Page(List<Row> items, long total) { }

    private static final String SCORED = """
        SELECT s.* FROM (
          SELECT t.*, (CASE WHEN t.same_gpu THEN 4 ELSE 0 END + CASE WHEN t.same_cpu THEN 2 ELSE 0 END
                       + CASE WHEN t.same_ram THEN 1 ELSE 0 END) AS score
          FROM (SELECT e.*,
                       (e.cpu_product_id IS NOT NULL AND e.cpu_product_id = ?::uuid) AS same_cpu,
                       (e.gpu_product_id IS NOT NULL AND e.gpu_product_id = ?::uuid) AS same_gpu,
                       (e.ram_gb IS NOT NULL AND e.ram_gb = ?::integer) AS same_ram,
                       (e.user_id = ?::uuid) AS mine
                FROM performance_experiences e
                WHERE e.status = 'PUBLISHED'%s) t) s
        WHERE (NOT ?::boolean OR s.score > 0)
        """;

    private final JdbcTemplate jdbc;

    public PerformanceExperienceDiscovery(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** {@code gameId} null ise tüm oyunlar; {@code similarOnly} yalnız çağıranın sistemine benzerleri bırakır. */
    public Page find(UUID viewerId, UUID gameId, String resolution, String graphicsPreset, HardwareSnapshot own,
            boolean similarOnly, int page, int size) {
        var filters = new StringBuilder();
        var args = new ArrayList<Object>();
        args.add(own == null ? null : own.cpuProductId());
        args.add(own == null ? null : own.gpuProductId());
        args.add(own == null ? null : own.ramGb());
        args.add(viewerId);
        if (gameId != null) {
            filters.append(" AND e.game_id = ?::uuid");
            args.add(gameId);
        }
        if (resolution != null) {
            filters.append(" AND e.resolution = ?");
            args.add(resolution);
        }
        if (graphicsPreset != null) {
            filters.append(" AND e.graphics_preset = ?");
            args.add(graphicsPreset);
        }
        args.add(similarOnly);
        var inner = SCORED.formatted(filters);
        Long total = jdbc.queryForObject("SELECT count(*) FROM (" + inner + ") c", Long.class, args.toArray());
        var pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add((long) page * size);
        var items = jdbc.query("SELECT * FROM (" + inner + ") r ORDER BY score DESC, published_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, _) -> new Row(
                rs.getObject("id", UUID.class), rs.getObject("game_id", UUID.class), rs.getString("game_title"),
                rs.getString("cpu_name"), rs.getString("gpu_name"), (Integer) rs.getObject("ram_gb"),
                rs.getString("resolution"), rs.getString("graphics_preset"), rs.getDouble("avg_fps"),
                rs.getString("note"), rs.getTimestamp("published_at").toInstant(), rs.getBoolean("same_cpu"),
                rs.getBoolean("same_gpu"), rs.getBoolean("same_ram"), rs.getBoolean("mine")), pageArgs.toArray());
        return new Page(items, total == null ? 0 : total);
    }
}
