-- 200 hesap, hesap başına 20 tamamlanmış oturum; ilk oturumda 5 metrik x 300 ölçüm (300 bin satır).
INSERT INTO device_links (id, auth_device_id, user_id, label, status, linked_at, created_at, updated_at)
SELECT bench_id('000000d1', u), bench_id('000000d2', u), bench_id('000000aa', u), 'Masaüstü', 'ACTIVE', now(), now(), now()
FROM generate_series(1, 200) u;

INSERT INTO performance_sessions (id, user_id, device_link_id, game_id, game_title, source, status, started_at, ended_at,
    created_at, updated_at, sample_count)
SELECT bench_id('000000c1', u * 100 + s), bench_id('000000aa', u), bench_id('000000d1', u), bench_id('0000009a', s),
    'Oyun ' || s, 'MANUAL', 'COMPLETED', now() - make_interval(days => s), now() - make_interval(days => s) + interval '1 hour',
    now(), now(), CASE WHEN s = 1 THEN 1500 ELSE 0 END
FROM generate_series(1, 200) u, generate_series(1, 20) s;

INSERT INTO performance_samples (id, session_id, user_id, device_link_id, batch_id, metric, value, captured_at, received_at, source)
SELECT gen_random_uuid(), bench_id('000000c1', u * 100 + 1), bench_id('000000aa', u), bench_id('000000d1', u),
    bench_id('000000b1', u), metric, 40 + (point * 7 + u) % 50,
    now() - interval '1 day' + make_interval(secs => point * 10), now(), 'DEVICE'
FROM generate_series(1, 200) u, generate_series(1, 300) point,
    unnest(ARRAY['FPS', 'CPU_TEMP_C', 'GPU_TEMP_C', 'CPU_USAGE_PERCENT', 'GPU_USAGE_PERCENT']) metric;
