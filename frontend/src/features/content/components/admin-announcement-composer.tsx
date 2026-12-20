"use client";

import { NextIntlClientProvider, useTranslations, type AbstractIntlMessages } from "next-intl";
import { useEffect, useState } from "react";
import { SessionProvider } from "@/features/auth";
import { Link } from "@/shared/lib/i18n/navigation";
import { ContentEditorScreen } from "./content-editor-screen";

// Mesaj yüklemesi bileşenler arasında paylaşılır (panel her açıldığında dosya yeniden indirilmez); hata olursa sıfırlanır.
let pending: Promise<AbstractIntlMessages> | null = null;

/** Yalnız editörün okuduğu `Content` ve oturum katmanının `Auth` metinleri; mesaj dosyası ayrı parçada, bir kez yüklenir. */
function loadMessages(): Promise<AbstractIntlMessages> {
  pending ??= import("@/shared/lib/i18n/messages/tr.json").then((module) => ({
    Content: module.default.Content,
    Auth: module.default.Auth
  }));
  return pending;
}

/** Yayımlanan duyurunun bildirimi ve haber akışında açan bağlantı; çeviri sağlayıcısının içinde çizilir. */
function PublishedNotice({ contentId }: { contentId: string }) {
  const t = useTranslations("Content.composer");
  return (
    <p role="status" className="mb-4 rounded-xl border border-border bg-surface-elevated px-4 py-3 text-sm text-text-primary">
      {t("published")}{" "}
      <Link
        href={{ pathname: "/community/news/[contentId]", params: { contentId } }}
        target="_blank"
        rel="noopener"
        className="font-semibold text-brand-text underline underline-offset-2"
      >
        {t("openInFeed")}
      </Link>
    </p>
  );
}

/**
 * Mevcut yönetim panelindeki "Resmî duyuru" bölümü: haber editörünün duyuru kipi (`ANNOUNCEMENT`). Ayrı bir panel veya
 * kullanıcı tarafında duyuru bölümü yoktur; yayımlanan duyuru Topluluk → Haberler akışında rozetle görünür ve haberlerle
 * aynı oy/yorum kurallarına tabidir, otomatik sabitlenmez. Yetki content-service'tedir (yalnız `ROLE_ADMIN` duyuru
 * oluşturabilir); arayüzdeki rol kontrolü yalnız ipucudur.
 *
 * Panel dil önekli site kökünün dışındadır (yalnız Türkçe dahili araç) ve çeviri/oturum sağlayıcısı içermez; editör
 * `useTranslations` ve `useSession` kullandığından ikisi burada kurulur (`AdminForumCreateForm` ile aynı yaklaşım).
 * Çeviri yüklenmeden çizilen yükleme ve hata metinleri sağlayıcı dışında kaldığı için çeviri dosyasından gelemez; panelin geri
 * kalanı gibi Türkçe yazılıdır. Sağlayıcının İÇİNDE çizilen "yayımlandı" bildirimi ise `Content.composer` anahtarlarını kullanır.
 */
export function AdminAnnouncementComposer() {
  // `messages`: yüklenen çeviriler (yükleme bitene kadar `null`); `failed`: mesaj dosyası indirilemedi.
  const [messages, setMessages] = useState<AbstractIntlMessages | null>(null);
  const [failed, setFailed] = useState(false);
  // Son yayımlanan duyurunun kimliği (bildirimde bağlantı olur); `round` editörü her yayından sonra boş forma sıfırlar.
  const [published, setPublished] = useState<string | null>(null);
  const [round, setRound] = useState(0);

  // Çeviri dosyası bir kez yüklenir; bileşen bu sırada kapanırsa sonuç yok sayılır (`active`).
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
        {published ? <PublishedNotice contentId={published} /> : null}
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
