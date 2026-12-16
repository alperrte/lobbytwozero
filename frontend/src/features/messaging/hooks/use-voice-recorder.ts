"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { messagingErrorKey } from "../services/messaging-errors";
import { startVoiceRecording, voiceMimeType, type VoiceRecording } from "../services/voice-recorder";
import type { Attachment, ConversationId } from "../types/messaging.types";
import { useMessaging } from "./use-messaging";

/** `ready`: süre doldu ya da gönderim başarısız; kayıt elde tutulur, kullanıcı gönderir ya da siler. */
export type VoiceStatus = "idle" | "starting" | "recording" | "ready" | "sending";

/** Sunucunun en kısa süresi 0,5 sn'dir. */
const MIN_VOICE_MS = 500;

/**
 * Sesli mesaj: kaydet, vazgeç ya da yükleyip gönder. Bileşen sökülünce (sohbet değişince) kayıt atılır ve mikrofon
 * bırakılır.
 */
export function useVoiceRecorder(conversationId: ConversationId, onSend: (attachment: Attachment, previewUrl: string) => void) {
  const { api } = useMessaging();
  const [supported] = useState(() => voiceMimeType() !== null);
  const [status, setStatus] = useState<VoiceStatus>("idle");
  const [seconds, setSeconds] = useState(0);
  const [errorKey, setErrorKey] = useState<string | null>(null);
  const recording = useRef<VoiceRecording | null>(null);
  const alive = useRef(true);

  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
      recording.current?.cancel();
      recording.current = null;
    };
  }, []);

  useEffect(() => {
    if (status !== "recording") return;
    const timer = setInterval(() => setSeconds((value) => value + 1), 1_000);
    return () => clearInterval(timer);
  }, [status]);

  const start = useCallback(async () => {
    setErrorKey(null);
    setSeconds(0);
    setStatus("starting");
    try {
      const started = await startVoiceRecording(() => setStatus("ready"));
      // İzin beklenirken sohbetten çıkıldıysa mikrofon açık kalmaz.
      if (!alive.current) {
        started.cancel();
        return;
      }
      recording.current = started;
      setStatus("recording");
    } catch {
      setErrorKey("micDenied");
      setStatus("idle");
    }
  }, []);

  const cancel = useCallback(() => {
    recording.current?.cancel();
    recording.current = null;
    setErrorKey(null);
    setStatus("idle");
  }, []);

  const send = useCallback(async () => {
    const current = recording.current;
    if (!current) return;
    setErrorKey(null);
    setStatus("sending");
    try {
      const clip = await current.stop();
      if (clip.durationMs < MIN_VOICE_MS || clip.silent) {
        recording.current = null;
        setErrorKey(clip.silent ? "voiceSilent" : "voiceTooShort");
        setStatus("idle");
        return;
      }
      const attachment = await api.upload(conversationId, clip.blob, () => undefined, clip.waveform).promise;
      if (!alive.current) return;
      const previewUrl = URL.createObjectURL(clip.blob);
      // Gönderilen mesaj iyimser görünümde bu adresi kısa süre kullanır; sunucu kaydı gelince bırakılır.
      setTimeout(() => URL.revokeObjectURL(previewUrl), 60_000);
      recording.current = null;
      setStatus("idle");
      onSend(attachment, previewUrl);
    } catch (error) {
      setErrorKey(messagingErrorKey(error));
      setStatus("ready");
    }
  }, [api, conversationId, onSend]);

  return { supported, status, seconds, errorKey, start, cancel, send };
}
