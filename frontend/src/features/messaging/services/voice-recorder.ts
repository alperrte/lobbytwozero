/**
 * Sesli mesaj kaydı (MSG-21). Sunucu yalnız Opus (WebM/Ogg) kabul eder; tarayıcı bunu üretemiyorsa kayıt hiç sunulmaz.
 * 32 kbit/sn ile 2 dakikalık kayıt 1 MB sınırının altında kalır. Dalga formu yalnız çizim içindir (64 adet 0–100).
 */
export const MAX_VOICE_MS = 120_000;
const BITS_PER_SECOND = 32_000;
const SAMPLE_MS = 100;
const BARS = 64;
const SILENCE_PEAK = 0.01;
const MIME_TYPES = ["audio/webm;codecs=opus", "audio/ogg;codecs=opus"];

/** `silent`: ölçülebildi ve mikrofondan hiç ses gelmedi (kapalı ya da yanlış giriş aygıtı). */
export type VoiceClip = { blob: Blob; waveform: number[]; durationMs: number; silent: boolean };

export type VoiceRecording = {
  /** Kaydı bitirir (süre dolduysa zaten bitmiştir) ve sonucu verir. */
  stop: () => Promise<VoiceClip>;
  /** Kaydı atar ve mikrofonu bırakır. */
  cancel: () => void;
};

export function voiceMimeType(): string | null {
  if (typeof MediaRecorder === "undefined" || !navigator.mediaDevices?.getUserMedia) return null;
  return MIME_TYPES.find((type) => MediaRecorder.isTypeSupported(type)) ?? null;
}

export function toWaveform(levels: readonly number[]): number[] {
  const peak = Math.max(0, ...levels);
  return Array.from({ length: BARS }, (_, bar) => {
    const from = Math.floor((bar * levels.length) / BARS);
    const to = Math.max(from + 1, Math.floor(((bar + 1) * levels.length) / BARS));
    const level = Math.max(0, ...levels.slice(from, to));
    return peak > 0 ? Math.round((level / peak) * 100) : 0;
  });
}

/** Ses düzeyi ölçer; ölçemiyorsa (Web Audio yok ya da askıda) `null` verir, kayıt yine çalışır. */
function levelMeter(stream: MediaStream): { read: () => number | null; close: () => void } {
  if (typeof AudioContext === "undefined") return { read: () => null, close: () => undefined };
  const context = new AudioContext();
  const analyser = context.createAnalyser();
  context.createMediaStreamSource(stream).connect(analyser);
  const samples = new Uint8Array(analyser.fftSize);
  return {
    read: () => {
      if (context.state !== "running") return null;
      analyser.getByteTimeDomainData(samples);
      let peak = 0;
      for (const sample of samples) peak = Math.max(peak, Math.abs(sample - 128) / 128);
      return peak;
    },
    close: () => void context.close().catch(() => undefined)
  };
}

/** Mikrofon izni ister ve kaydı başlatır. Süre dolunca kayıt durur ve `onLimit` çağrılır. */
export async function startVoiceRecording(onLimit: () => void): Promise<VoiceRecording> {
  const mimeType = voiceMimeType();
  if (!mimeType) throw new Error("unsupported");
  const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
  const recorder = new MediaRecorder(stream, { mimeType, audioBitsPerSecond: BITS_PER_SECOND });
  const meter = levelMeter(stream);
  const chunks: Blob[] = [];
  const levels: number[] = [];
  const startedAt = Date.now();
  const sampler = setInterval(() => {
    const level = meter.read();
    if (level !== null) levels.push(level);
  }, SAMPLE_MS);
  let limit: ReturnType<typeof setTimeout> | null = null;

  const release = () => {
    clearInterval(sampler);
    if (limit) clearTimeout(limit);
    for (const track of stream.getTracks()) track.stop();
    meter.close();
  };

  const done = new Promise<VoiceClip>((resolve) => {
    recorder.ondataavailable = (event) => chunks.push(event.data);
    recorder.onstop = () => {
      release();
      resolve({
        blob: new Blob(chunks, { type: mimeType.split(";")[0] }),
        waveform: toWaveform(levels),
        durationMs: Math.min(MAX_VOICE_MS, Date.now() - startedAt),
        silent: levels.length > 0 && Math.max(...levels) < SILENCE_PEAK
      });
    };
  });

  const finish = () => {
    if (recorder.state !== "inactive") recorder.stop();
  };

  recorder.start();
  limit = setTimeout(() => {
    finish();
    onLimit();
  }, MAX_VOICE_MS);

  return {
    stop: () => {
      finish();
      return done;
    },
    cancel: () => {
      finish();
      release();
    }
  };
}
