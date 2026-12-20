"use client";

import { NextIntlClientProvider, type AbstractIntlMessages } from "next-intl";
import { useEffect, useState } from "react";
import { ForumForm } from "./forums-screen";

/** Form geri çağrıları: iptal ve başarıyla oluşturma. */
type Props = { onCancel: () => void; onCreated: () => void };

/** Mesaj dosyası yükleme sözü; form ilk açıldığında bir kez kurulur, başarısızlıkta sıfırlanır (yeniden denenebilsin). */
let pending: Promise<AbstractIntlMessages> | null = null;

/** Yalnız `Community` ad alanının Türkçe metinleri; mesaj dosyası ayrı parçada, form ilk açıldığında bir kez yüklenir. */
function loadCommunityMessages(): Promise<AbstractIntlMessages> {
  pending ??= import("@/shared/lib/i18n/messages/tr.json").then((module) => ({ Community: module.default.Community }));
  return pending;
}

/**
 * Ortak yönetim panelindeki (Community → Forumlar) forum oluşturma formu. Panel dil önekli site kökünün dışındadır ve
 * `NextIntlClientProvider` içermez (yalnız Türkçe dahili araç); `ForumForm` ve `GamePicker` metinleri `useTranslations`
 * ile okuduğundan sağlayıcı burada, yalnız Community metinleriyle kurulur. Yükleme/hata metinleri bu yüzden çeviri
 * dosyasından gelemez; panelin geri kalanı gibi Türkçe yazılıdır (bu metinler bilerek i18n'e taşınmamıştır).
 */
export function AdminForumCreateForm(props: Props) {
  const [messages, setMessages] = useState<AbstractIntlMessages | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    loadCommunityMessages().then(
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
        Form yüklenemedi. Sayfayı yenileyip tekrar dene.
      </p>
    );
  }
  if (!messages) {
    return (
      <p role="status" className="text-sm text-text-secondary">
        Form yükleniyor…
      </p>
    );
  }
  return (
    <NextIntlClientProvider locale="tr" messages={messages} timeZone="Europe/Istanbul">
      <ForumForm {...props} />
    </NextIntlClientProvider>
  );
}
