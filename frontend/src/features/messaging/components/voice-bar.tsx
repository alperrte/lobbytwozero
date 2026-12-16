"use client";

import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { iconButtonClass } from "@/shared/components/ui/styles";
import type { VoiceStatus } from "../hooks/use-voice-recorder";

type VoiceBarProps = {
  status: VoiceStatus;
  seconds: number;
  onCancel: () => void;
  onSend: () => void;
};

/** Kayıt sürerken yazma satırının yerine geçer: sil, süre, gönder. */
export function VoiceBar({ status, seconds, onCancel, onSend }: Readonly<VoiceBarProps>) {
  const t = useTranslations("Messaging.composer");
  const busy = status === "sending";
  const time = `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
  const label = busy ? t("sendingRecording") : status === "ready" ? t("recordReady") : t("recording");
  return (
    <div className="flex items-center gap-2">
      <button type="button" onClick={onCancel} disabled={busy} aria-label={t("discardRecording")} className={iconButtonClass}>
        <Icon name="trash" />
      </button>
      <p role="status" className="flex min-h-10 flex-1 items-center gap-2 rounded-xl bg-surface-elevated px-3.5 text-sm text-text-secondary">
        {status === "recording" ? <span aria-hidden="true" className="size-2 animate-pulse rounded-full bg-primary motion-reduce:animate-none" /> : null}
        <span className="font-semibold tabular-nums text-text-primary">{time}</span>
        {label}
      </p>
      <button
        type="button"
        onClick={onSend}
        disabled={busy}
        aria-label={t("sendRecording")}
        className="inline-flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary text-primary-foreground transition-colors hover:bg-primary/88 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus disabled:opacity-50"
      >
        <Icon name="send" />
      </button>
    </div>
  );
}
