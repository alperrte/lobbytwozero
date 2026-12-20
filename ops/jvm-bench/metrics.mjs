// bench.mjs'in saf hesapları: konteyner çıktısını okuma, tekrarları özetleme ve varyant kararı.

const MEBIBYTE_IN_KB = 1024;
const LIMITS = { pssStrong: 25, pssCandidate: 10, p95: 10, readiness: 15 };
export const MAX_BASELINE_DRIFT_PERCENT = 10;

/** `/proc/1/smaps_rollup` metnindeki RSS ve PSS (MiB). */
export function parseMemory(text) {
  const field = (name) => Number(new RegExp(`^${name}:\\s+(\\d+) kB`, 'm').exec(text)?.[1]) / MEBIBYTE_IN_KB;
  return { rss: field('Rss'), pss: field('Pss') };
}

/** `-Xlog:gc` günlüğü: duraklama sayısı, toplam/en uzun süre (ms) ve tam toplama sayısı. */
export function parseGc(text) {
  const pauses = [...text.matchAll(/Pause (\w+).* ([\d.]+)ms$/gm)].map(([, kind, millis]) => ({ kind, millis: Number(millis) }));
  return { count: pauses.length, full: pauses.filter(({ kind }) => kind === 'Full').length,
    totalMs: pauses.reduce((sum, { millis }) => sum + millis, 0), maxMs: Math.max(0, ...pauses.map(({ millis }) => millis)) };
}

/** `ad=-XX:... --memory=...` varyantını JVM ve Docker bayraklarına ayırır. */
export function parseVariant(text) {
  const [, name, rest] = /^([\w.-]+)=(.*)$/.exec(text) ?? [];
  if (!name) throw new Error(`Varyant "ad=bayraklar" biçiminde olmalı: ${text}`);
  const flags = rest.split(/\s+/).filter(Boolean);
  const docker = flags.filter((flag) => /^--(memory|cpus|env)=/.test(flag));
  return { name, docker, jvm: flags.filter((flag) => !docker.includes(flag)) };
}

export function median(values) {
  const sorted = [...values].sort((left, right) => left - right);
  const middle = Math.floor(sorted.length / 2);
  return sorted.length % 2 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
}

/** Aynı varyantın koşularını ölçüt başına ortanca/en az/en çok değere indirger. */
export function summarize(runs) {
  const numeric = Object.keys(runs[0]).filter((key) => typeof runs[0][key] === 'number');
  return Object.fromEntries(numeric.map((key) => {
    const values = runs.map((run) => run[key]);
    return [key, { median: median(values), min: Math.min(...values), max: Math.max(...values) }];
  }));
}

export const changePercent = (before, after) => (after - before) / before * 100;

/** Planın kabul ölçütleri. Dönen nedenler boşsa varyant güvenlidir. */
export function judge(baseline, variant) {
  const change = (key) => changePercent(baseline[key].median, variant[key].median);
  const rejections = [
    variant.crashes.max > 0 && 'çökme/OOM/yeniden başlama',
    variant.failureRate.max > baseline.failureRate.max && 'hata oranı arttı',
    change('p95') > LIMITS.p95 && `p95 %${change('p95').toFixed(0)} arttı`,
    change('readyMs') > LIMITS.readiness && `hazır olma %${change('readyMs').toFixed(0)} uzadı`,
  ].filter(Boolean);
  const saving = -change('loadPss');
  const verdict = rejections.length ? 'RET' : saving >= LIMITS.pssStrong ? 'GÜÇLÜ' : saving >= LIMITS.pssCandidate ? 'ADAY' : 'ETKİSİZ';
  return { verdict, saving, rejections };
}
