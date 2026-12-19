package com.ltz.performance.infrastructure.persistence.repository;

import com.ltz.performance.application.port.HardwareSnapshot;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Yayımlanmış deneyimlerin keşif sorgusu. Yalnız PUBLISHED satırlar okunur. Yazar kimliği ({@code user_id}) kartta
 * yazarın adı ve avatarı User Service toplu kartından gösterilsin diye döner; {@code hardware_profile_id} hiç seçilmez.
 * Benzerlik sırası: aynı GPU > aynı CPU > aynı RAM, ardından en yeni. Ağırlıklar SQL'de 4/2/1'dir: ikilik
 * ağırlıklar olduğundan üst parça hiçbir alt parça birleşimiyle yenilemez (GPU, FPS'i en çok belirleyen bileşendir;
 * CPU ikinci, RAM sonuncudur). SQL tamamen sabittir (isteğe bağlı filtreler `? IS NULL OR ...` ile); kullanıcı girdisi yalnız bağlı parametredir.
 */
@Repository
public class PerformanceExperienceDiscovery {
    /** Bir keşif satırı; benzerlik bayrakları katalog ürün kimliklerinden gelir, {@code authorId} paylaşanın hesabıdır. */
    public record Row(UUID id, UUID authorId, UUID gameId, String gameTitle, String cpuName, String gpuName, Integer ramGb,
            String resolution, String graphicsPreset, double avgFps, String note, Instant publishedAt,
            boolean sameCpu, boolean sameGpu, boolean sameRam, boolean mine) { }

    public record Page(List<Row> items, long total) { }

    /** Keşif filtreleri ve sayfalama; null filtre "hepsi" demektir. */
    public record Query(UUID gameId, String resolution, String graphicsPreset, boolean similarOnly, int page, int size) { }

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
                WHERE e.status = 'PUBLISHED'
                  AND (?::uuid IS NULL OR e.game_id = ?::uuid)
                  AND (?::text IS NULL OR e.resolution = ?::text)
                  AND (?::text IS NULL OR e.graphics_preset = ?::text)) t) s
        WHERE (NOT ?::boolean OR s.score > 0)
        """;
    private static final String COUNT = "SELECT count(*) FROM (" + SCORED + ") c";
    private static final String PAGE =
            "SELECT * FROM (" + SCORED + ") r ORDER BY score DESC, published_at DESC, id DESC LIMIT ? OFFSET ?";

    private final JdbcTemplate jdbc;

    public PerformanceExperienceDiscovery(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** {@code gameId} null ise tüm oyunlar; {@code similarOnly} yalnız çağıranın sistemine benzerleri bırakır. */
    public Page find(UUID viewerId, Query query, HardwareSnapshot own) {
        var args = new ArrayList<Object>();
        args.add(own == null ? null : own.cpuProductId());
        args.add(own == null ? null : own.gpuProductId());
        args.add(own == null ? null : own.ramGb());
        args.add(viewerId);
        args.add(query.gameId());
        args.add(query.gameId());
        args.add(query.resolution());
        args.add(query.resolution());
        args.add(query.graphicsPreset());
        args.add(query.graphicsPreset());
        args.add(query.similarOnly());
        Long total = jdbc.queryForObject(COUNT, Long.class, args.toArray());
        var pageArgs = new ArrayList<>(args);
        pageArgs.add(query.size());
        pageArgs.add((long) query.page() * query.size());
        var items = jdbc.query(PAGE, (rs, _) -> new Row(
                rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getObject("game_id", UUID.class), rs.getString("game_title"),
                rs.getString("cpu_name"), rs.getString("gpu_name"), (Integer) rs.getObject("ram_gb"),
                rs.getString("resolution"), rs.getString("graphics_preset"), rs.getDouble("avg_fps"),
                rs.getString("note"), rs.getTimestamp("published_at").toInstant(), rs.getBoolean("same_cpu"),
                rs.getBoolean("same_gpu"), rs.getBoolean("same_ram"), rs.getBoolean("mine")), pageArgs.toArray());
        return new Page(items, total == null ? 0 : total);
    }
}
