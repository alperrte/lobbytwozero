package com.ltz.game.infrastructure.persistence.repository;

import com.ltz.game.application.port.GameProvider.Achievement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class GameAchievementSyncRepository {
    private static final String EXTERNAL_ID = "external_id";
    public record Target(UUID gameId, String externalId, int failures) { }
    public record Status(String externalId, String outcome, Instant lastSuccess, Instant nextAttempt, boolean leased) { }

    private static final String STEAM_MAPPING = """
        select case when count(*)=1 then min(external_id) end from game_external_refs where game_id = ? and provider = 'STEAM'
        """;
    private static final String UPSERT = """
        insert into game_achievement_definitions
          (id,game_id,code,title,description,created_at,updated_at,provider,external_id,icon_url,locked_icon_url,hidden,global_percent,title_tr,description_tr)
        values (?,?,?, ?,?,?,?, 'STEAM',?,?,?,?,?,?,?)
        on conflict (game_id,provider,external_id) do update set
          title=excluded.title, description=excluded.description, icon_url=excluded.icon_url,
          locked_icon_url=excluded.locked_icon_url, hidden=excluded.hidden,
          global_percent=coalesce(excluded.global_percent,game_achievement_definitions.global_percent),
          title_tr=coalesce(excluded.title_tr,game_achievement_definitions.title_tr),
          description_tr=case when excluded.title_tr is null then game_achievement_definitions.description_tr else excluded.description_tr end,
          updated_at=excluded.updated_at, version=game_achievement_definitions.version+1
        """;
    private final JdbcTemplate jdbc;

    public GameAchievementSyncRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public String steamAppId(UUID gameId) { return jdbc.queryForObject(STEAM_MAPPING, String.class, gameId); }

    public Optional<Target> due(Instant now, String steamAppIds, boolean popularOnly) {
        return due(now, steamAppIds, popularOnly, false);
    }

    public Optional<Target> retryDue(Instant now, String steamAppIds) {
        return due(now, steamAppIds, false, true);
    }

    private Optional<Target> due(Instant now, String steamAppIds, boolean popularOnly, boolean retryOnly) {
        return jdbc.query("""
            select g.id, ref.external_id, coalesce(s.failures,0) as failures
            from games g join (
                select game_id, min(external_id) as external_id from game_external_refs
                where provider='STEAM' group by game_id having count(*)=1
            ) ref on ref.game_id=g.id
            left join game_achievement_sync s on s.game_id=g.id
            where g.status='ACTIVE' and (s.game_id is null or s.next_attempt_at<=?)
              and (? = '' or ref.external_id = any(string_to_array(?, ',')))
              and (not ? or g.editor_rank is not null)
              and (not ? or s.outcome='UNAVAILABLE')
            order by coalesce(s.next_attempt_at,g.created_at),g.id limit 1
            """, (rs, _) -> new Target(rs.getObject("id", UUID.class), rs.getString(EXTERNAL_ID), rs.getInt("failures")),
                Timestamp.from(now), steamAppIds, steamAppIds, popularOnly, retryOnly).stream().findFirst();
    }

    public Optional<Target> requested(Instant now, String steamAppIds, List<UUID> ids) {
        if (ids.isEmpty()) return Optional.empty();
        var order = ids.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining(","));
        return jdbc.query("""
            select g.id, min(r.external_id) as external_id, coalesce(s.failures,0) as failures
            from unnest(string_to_array(?, ',')::uuid[]) with ordinality requested(id, priority)
            join games g on g.id=requested.id and g.status='ACTIVE'
            join game_external_refs r on r.game_id=g.id and r.provider='STEAM'
            left join game_achievement_sync s on s.game_id=g.id
            where s.game_id is null or s.next_attempt_at<=?
            group by g.id,s.failures,requested.priority
            having count(*)=1 and (? = '' or min(r.external_id) = any(string_to_array(?, ',')))
            order by requested.priority limit 1
            """, (rs, _) -> new Target(rs.getObject("id", UUID.class), rs.getString(EXTERNAL_ID), rs.getInt("failures")),
                order, Timestamp.from(now), steamAppIds, steamAppIds).stream().findFirst();
    }

    public boolean claim(Target target, UUID lease, Instant now, Instant expiry) {
        return jdbc.update("""
            insert into game_achievement_sync(game_id,external_id,outcome,next_attempt_at,lease)
            values (?,?,'PENDING',?,?)
            on conflict(game_id) do update set next_attempt_at=excluded.next_attempt_at, lease=excluded.lease
            where game_achievement_sync.next_attempt_at<=?
            """, target.gameId(), target.externalId(), Timestamp.from(expiry), lease, Timestamp.from(now)) == 1;
    }

    public Optional<Status> status(UUID gameId) {
        return jdbc.query("""
            select external_id,outcome,last_success_at,next_attempt_at,lease is not null as leased from game_achievement_sync where game_id=?
            """, (rs, _) -> {
                Timestamp success = rs.getTimestamp("last_success_at");
                return new Status(rs.getString(EXTERNAL_ID), rs.getString("outcome"), success == null ? null : success.toInstant(),
                        rs.getTimestamp("next_attempt_at").toInstant(), rs.getBoolean("leased"));
            }, gameId).stream().findFirst();
    }

    public boolean finish(Target target, UUID lease, String outcome, Instant success, Instant retry, int failures) {
        return jdbc.update("""
            update game_achievement_sync set external_id=?, outcome=?, last_success_at=coalesce(?,last_success_at),
                next_attempt_at=?, failures=?, lease=null where game_id=? and lease=?
            """, target.externalId(), outcome, success == null ? null : Timestamp.from(success), Timestamp.from(retry),
                failures, target.gameId(), lease) == 1;
    }

    public void replace(UUID gameId, List<Achievement> items, Instant now) {
        Timestamp time = Timestamp.from(now);
        List<Object[]> rows = items.stream().map(item -> parameters(gameId, item, time)).toList();
        jdbc.batchUpdate(UPSERT, rows);
        // Sadece bu aktarımın kapsamındaki sağlayıcı satırları kaldırılır. Yönetici tanımları korunur.
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("""
                delete from game_achievement_definitions where game_id=? and provider='STEAM'
                  and external_id <> all (?)
                """);
            statement.setObject(1, gameId);
            statement.setArray(2, connection.createArrayOf("text", items.stream().map(Achievement::externalId).toArray(String[]::new)));
            return statement;
        });
    }

    private static Object[] parameters(UUID gameId, Achievement item, Timestamp time) {
        UUID id = UUID.nameUUIDFromBytes((gameId + "/STEAM/" + item.externalId()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new Object[]{id, gameId, "steam:" + id, item.title(), item.description(), time, time,
                item.externalId(), item.iconUrl(), item.lockedIconUrl(), item.hidden(), item.globalPercent(), item.titleTr(), item.descriptionTr()};
    }
}
