-- 50 marka, 20 bin ürün, 200 hesap ve hesap başına 3 profil x 5 bileşen.
INSERT INTO hardware_brands (id, name, normalized_name)
SELECT bench_id('000000b1', b), 'Marka ' || b, 'marka ' || b FROM generate_series(1, 50) b;

INSERT INTO hardware_products (id, category, model, normalized_model, capacity_gb, clock_mhz, core_count, power_watts, memory_type, socket)
SELECT bench_id('000000f1', p), (ARRAY['CPU', 'GPU', 'RAM', 'MOTHERBOARD', 'STORAGE'])[1 + p % 5],
    'Model ' || p, 'model ' || p, 8 * (1 + p % 16), 2000 + p % 3000, 2 + p % 30, 50 + p % 400,
    (ARRAY['DDR4', 'DDR5'])[1 + p % 2], (ARRAY['AM5', 'LGA1700', 'LGA1851'])[1 + p % 3]
FROM generate_series(1, 20000) p;

INSERT INTO hardware_product_brands (product_id, brand_id)
SELECT bench_id('000000f1', p), bench_id('000000b1', 1 + p % 50) FROM generate_series(1, 20000) p;

INSERT INTO hardware_profiles (id, user_id, name, device_type, created_at, updated_at)
SELECT bench_id('000000c1', u * 100 + s), bench_id('000000aa', u), 'Bilgisayar ' || s, 'DESKTOP', now(), now()
FROM generate_series(1, 200) u, generate_series(1, 3) s;

INSERT INTO hardware_profile_components (id, profile_id, category, model_name, quantity, created_at, updated_at)
SELECT gen_random_uuid(), bench_id('000000c1', u * 100 + s), category, 'Model ' || category, 1, now(), now()
FROM generate_series(1, 200) u, generate_series(1, 3) s, unnest(ARRAY['CPU', 'GPU', 'RAM', 'MOTHERBOARD', 'STORAGE']) category;
