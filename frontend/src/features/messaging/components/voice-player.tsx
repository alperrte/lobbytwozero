"use client";

import { useRef, useState } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";

const clock = (seconds: number) => `${Math.floor(seconds / 60)}:${String(Math.floor(seconds % 60)).padStart(2, "0")}`;

/**
 * Sesli mesaj oynatıcısı (MSG-21): oynat/duraklat, ileri sarma ve süre. Tarayıcının kendi denetimleri kullanılmaz; onlar
 * "indir" seçeneği sunar. Süre sunucunun hesapladığı değerdir, dosya yalnız oynatılınca indirilir.
 */
export function VoicePlayer({ src, durationMs }: Readonly<{ src: string; durationMs: number }>) {
  const t = useTranslations("Messaging.bubble");
  const audio = useRef<HTMLAudioElement>(null);
  const [playing, setPlaying] = useState(false);
  const [position, setPosition] = useState(0);
  const [failed, setFailed] = useState(false);
  const total = durationMs / 1000;

  function toggle() {
    const element = audio.current;
    if (!element) return;
    if (playing) {
      element.pause();
      return;
    }
    setFailed(false);
    element.play().catch(() => setFailed(true));
  }

  return (
    <div role="group" aria-label={t("voice", { seconds: Math.round(total) })} className="flex w-56 max-w-full items-center gap-2">
      <audio
        ref={audio}
        src={src}
        preload="none"
        onPlay={() => setPlaying(true)}
        onPause={() => setPlaying(false)}
        onEnded={() => {
          setPlaying(false);
          setPosition(0);
        }}
        onTimeUpdate={(event) => setPosition(event.currentTarget.currentTime)}
        onError={() => setFailed(true)}
      />
      <button
        type="button"
        onClick={toggle}
        aria-label={playing ? t("pause") : t("play")}
        className="inline-flex size-9 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground hover:bg-primary/88 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
      >
        <Icon name={playing ? "pause" : "play"} className="size-4" />
      </button>
      <input
        type="range"
        min={0}
        max={total || 1}
        step={0.1}
        value={Math.min(position, total || 1)}
        aria-label={t("seek")}
        onChange={(event) => {
          const next = Number(event.target.value);
          if (audio.current) audio.current.currentTime = next;
          setPosition(next);
        }}
        className="h-1.5 min-w-0 flex-1 accent-primary"
      />
      <span className="shrink-0 text-xs tabular-nums text-text-secondary">{failed ? t("playFailed") : clock(playing || position > 0 ? position : total)}</span>
    </div>
  );
}
