"use client";

import { NextIntlClientProvider, type AbstractIntlMessages } from "next-intl";
import { useEffect, useState } from "react";
import { SessionProvider } from "@/features/auth";
import { Link } from "@/shared/lib/i18n/navigation";
import { ContentEditorScreen } from "./content-editor-screen";

let pending: Promise<AbstractIntlMessages> | null = null;

/** Yalnız editörün okuduğu `Content` ve oturum katmanının `Auth` metinleri; mesaj dosyası ayrı parçada, bir kez yüklenir. */
function loadMessages(): Promise<AbstractIntlMessages> {
  pending ??= import("@/shared/lib/i18n/messages/tr.json").then((module) => ({
    Content: module.default.Content,
    Auth: module.default.Auth
  }));
  return pending;
}

/**
 * Mevcut yönetim panelindeki "Resmî duyuru" bölümü: haber editörünün duyuru kipi (`ANNOUNCEMENT`). Ayrı bir panel veya
 * kullanıcı tarafında duyuru bölümü yoktur; yayımlanan duyuru Topluluk → Haberler akışında rozetle görünür ve haberlerle
 * aynı oy/yorum kurallarına tabidir, otomatik sabitlenmez. Yetki content-service'tedir (yalnız `ROLE_ADMIN` duyuru
 * oluşturabilir); arayüzdeki rol kontrolü yalnız ipucudur.
 *
 * Panel dil önekli site kökünün dışındadır (yalnız Türkçe dahili araç) ve çeviri/oturum sağlayıcısı içermez; editör
 * `useTranslations` ve `useSession` kullandığından ikisi burada kurulur (`AdminForumCreateForm` ile aynı yaklaşım).
 * Yükleme/hata metinleri bu yüzden çeviri dosyasından gelemez; panelin geri kalanı gibi Türkçe yazılıdır.
 */
export function AdminAnnouncementComposer() {
  const [messages, setMessages] = useState<AbstractIntlMessages | null>(null);
  const [failed, setFailed] = useState(false);
  const [published, setPublished] = useState<string | null>(null);
  const [round, setRound] = useState(0);

  useEffect(() => {
    let active = true;
    loadMessages().then(
      (loaded) => {
        if (active) setMessages(loaded);
      },
      () => {
        pending = null;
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
        Duyuru editörü yüklenemedi. Sayfayı yenileyip tekrar dene.
      </p>
    );
  }
  if (!messages) {
    return (
      <p role="status" className="text-sm text-text-secondary">
        Duyuru editörü yükleniyor…
      </p>
    );
  }
  return (
    <NextIntlClientProvider locale="tr" messages={messages} timeZone="Europe/Istanbul">
      <SessionProvider>
        {published ? (
          <p role="status" className="mb-4 rounded-xl border border-border bg-surface-elevated px-4 py-3 text-sm text-text-primary">
            Duyuru yayımlandı.{" "}
            <Link
              href={{ pathname: "/community/news/[contentId]", params: { contentId: published } }}
              target="_blank"
              rel="noopener"
              className="font-semibold text-brand-text underline underline-offset-2"
            >
              Haberler akışında aç
            </Link>
          </p>
        ) : null}
        <ContentEditorScreen
          key={round}
          mode="announcement"
          embedded
          onPublished={(id) => {
            setPublished(id);
            setRound((value) => value + 1);
          }}
        />
      </SessionProvider>
    </NextIntlClientProvider>
  );
}
