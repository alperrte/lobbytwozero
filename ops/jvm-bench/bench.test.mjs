import assert from 'node:assert/strict';
import { describe, it } from 'node:test';
import { judge, median, parseGc, parseMemory, parseVariant, summarize } from './metrics.mjs';

const BASE = { loadPss: 600, p95: 10, readyMs: 6000, failureRate: 0, crashes: 0 };
const verdict = (changes) => judge(summarize([BASE]), summarize([{ ...BASE, ...changes }])).verdict;

describe('konteyner çıktısı', () => {
  it('smaps_rollup içinden RSS ve PSS değerini MiB okur', () => {
    const text = '5600-7fff ---p 00000000 00:00 0 [rollup]\nRss:              524288 kB\nPss:              512000 kB\nPss_Anon:         1024 kB\n';
    assert.deepEqual(parseMemory(text), { rss: 512, pss: 500 });
  });

  it('GC duraklamalarını toplar, eşzamanlı aşamaları saymaz', () => {
    const text = `[0.9s] GC(0) Pause Young (Normal) (G1 Evacuation Pause) 24M->6M(256M) 4.500ms
[1.0s] GC(1) Concurrent Mark Cycle 12.000ms
[2.0s] GC(2) Pause Full (Metadata GC Threshold) 30M->20M(64M) 20.250ms\n`;
    assert.deepEqual(parseGc(text), { count: 2, full: 1, totalMs: 24.75, maxMs: 20.25 });
    assert.deepEqual(parseGc(''), { count: 0, full: 0, totalMs: 0, maxMs: 0 });
  });
});

describe('varyant', () => {
  it('JVM ve Docker bayraklarını ayırır', () => {
    assert.deepEqual(parseVariant('kucuk=-XX:+UseSerialGC -Xmx192m --memory=384m --cpus=1 --env=MALLOC_ARENA_MAX=2'),
      { name: 'kucuk', jvm: ['-XX:+UseSerialGC', '-Xmx192m'], docker: ['--memory=384m', '--cpus=1', '--env=MALLOC_ARENA_MAX=2'] });
    assert.deepEqual(parseVariant('baseline='), { name: 'baseline', jvm: [], docker: [] });
  });

  it('adsız varyantı reddeder', () => assert.throws(() => parseVariant('-Xmx192m'), /biçiminde olmalı/));
});

describe('özet ve karar', () => {
  it('ortanca tek ve çift sayıda koşuda doğrudur', () => {
    assert.equal(median([9, 1, 5]), 5);
    assert.equal(median([4, 1, 3, 2]), 2.5);
  });

  it('kazancı yük altındaki PSS ile sınıflar', () => {
    assert.equal(verdict({ loadPss: 450 }), 'GÜÇLÜ');
    assert.equal(verdict({ loadPss: 540 }), 'ADAY');
    assert.equal(verdict({ loadPss: 541 }), 'ETKİSİZ');
  });

  it('regresyonu olan varyantı kazancı ne olursa olsun reddeder', () => {
    for (const regression of [{ p95: 11.1 }, { readyMs: 6901 }, { failureRate: 0.001 }, { crashes: 1 }]) {
      assert.equal(verdict({ loadPss: 300, ...regression }), 'RET');
    }
  });
});
