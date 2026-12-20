"use client";

import { NextIntlClientProvider, type AbstractIntlMessages } from "next-intl";
import { useEffect, useState } from "react";
import { SessionProvider } from "@/features/auth";
import { ModerationQueue } from "./moderation-screen";

/**
 * Yönetim panelindeki "Raporlar" bölümü. Panel dil önekli site kökünün dışındadır (yalnız Türkçe dahili araç) ve
 * çeviri/oturum sağlayıcısı içermez; kuyruk `useTranslations` ve `useRequireSession` kullandığından ikisi burada kurulur.
 * Kuyruk birçok ad alanı okuduğu (moderasyon, topluluk, donanım) için mesaj dosyasının tamamı yüklenir.
 */
export function ConsoleModerationQueue() {
  const [messages, setMessages] = useState<AbstractIntlMessages | null>(null);
  const [failed, setFailed] = useState(false);

  // Bileşen yükleme bitmeden kapanırsa sonuç yok sayılır (`active`).
  useEffect(() => {
    let active = true;
    import("@/shared/lib/i18n/messages/tr.json").then(
      (module) => {
        if (active) setMessages(module.default);
      },
      () => {
        if (active) setFailed(true);
      }
    );
    return () => {
      active = false;
    };
  }, []);

  if (failed) {
    return (
      <p role="alert" className="text-sm text-brand-text">
        Rapor kuyruğu yüklenemedi. Sayfayı yenileyip tekrar dene.
      </p>
    );
  }
  if (!messages) {
    return (
      <p role="status" className="text-sm text-text-secondary">
        Rapor kuyruğu yükleniyor…
      </p>
    );
  }
  return (
    <NextIntlClientProvider locale="tr" messages={messages} timeZone="Europe/Istanbul">
      <SessionProvider>
        <ModerationQueue />
      </SessionProvider>
    </NextIntlClientProvider>
  );
}
