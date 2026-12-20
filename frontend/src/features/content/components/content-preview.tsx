"use client";

import { useId, useState } from "react";
import { useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import { LIMITS, isBlankText } from "../schemas/content.schema";
import type { ContentLocale, ContentType, LocaleText } from "../types/content.types";
import { BodyText } from "./body-text";
import { Chip, TypeBadge } from "./content-ui";
import { ContentGallery, type GalleryImage } from "./content-gallery";

type Device = "desktop" | "mobile";

/** Önizlemenin ihtiyacı olan alanlar: editör taslağından üretilir, sunucuya hiç gitmez. */
type PreviewModel = {
  type: ContentType;
  locale: ContentLocale;
  text: LocaleText;
  categories: string[];
  /** Yayındaki sırayla bütün görseller: kayıtlı (silinmek üzere işaretlenmemiş) görseller, ardından yüklenecekler. */
  images: GalleryImage[];
  gameTitle: string | null;
  authorId: string;
  authorName: string;
  avatarUrl: string | null;
};

/**
 * Canlı önizleme. Düzen Topluluk "Gönderi oluştur" önizlemesiyle uyumludur (kırmızı çizgili "Önizleme" başlığı, kısa ipucu,
 * altında tek oval kart); Community bileşeni kullanılmaz. Kartın içeriği yayımlanan haberle aynı sıradadır: yazar + "şimdi",
 * rozetler (resmî duyuru, kategori, oyun), başlık, özet, görseller ve haber metni. Yazı boyutları gerçek haber kartıyla aynıdır
 * (başlık `text-xl`, özet ve metin 15 px). Birden çok görselde sağ/sol oklar, dokunarak kaydırma, "1/3" sayacı ve etkin görsel
 * noktaları vardır (Content galerisi; tek görselde kontrol çizilmez). Masaüstü/Mobil seçimi yalnız kartın
 * genişliğini değiştirir; iki görünümde de bütün çerçeveler ovaldir. Önizleme salt görüntüdür (bağlantı/düğme içermez).
 */
export function ContentPreview({ model, compact = false }: { model: PreviewModel; compact?: boolean }) {
  const t = useTranslations("Content.preview");
  const headingId = useId();
  // Masaüstü/mobil seçimi yalnız kartın genişliğini değiştirir.
  const [device, setDevice] = useState<Device>("desktop");
  // Metin yokken kart yerine "önizleme için yazmaya başla" notu gösterilir.
  const empty = isBlankText(model.text);
  const mobile = device === "mobile";
  const official = model.type === "ANNOUNCEMENT";

  return (
    <section aria-labelledby={headingId}>
      <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <span aria-hidden="true" className="h-4 w-1 rounded-full bg-primary" />
          <h2 id={headingId} className="font-display text-base font-semibold text-text-primary">
            {t("title")}
          </h2>
        </div>
        <div role="group" aria-label={t("device")} className="inline-flex rounded-full border border-border bg-surface p-0.5">
          {(["desktop", "mobile"] as const).map((value) => (
            <button
              key={value}
              type="button"
              aria-pressed={device === value}
              onClick={() => setDevice(value)}
              className={cn(
                "inline-flex min-h-9 items-center gap-1.5 rounded-full px-3.5 text-xs font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
                device === value ? "bg-primary text-primary-foreground" : "text-text-secondary hover:text-text-primary"
              )}
            >
              {t(value)}
            </button>
          ))}
        </div>
      </div>
      {!compact ? <p className="mb-3 text-sm leading-5 text-text-secondary">{t("help")}</p> : null}

      <div className={cn(mobile && "ltz-device-mobile")}>
        <article
          lang={model.locale}
          aria-label={t("region")}
          tabIndex={0}
          className={cn(
            "max-h-[70vh] overflow-y-auto rounded-2xl border border-border bg-surface focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
            mobile ? "p-4" : "p-4 sm:px-6 sm:py-5"
          )}
        >
          <header className="flex flex-wrap items-center gap-x-4 gap-y-2">
            <div className="flex min-w-0 items-center gap-3">
              <Avatar seed={model.authorId} imageUrl={model.avatarUrl} ring size="sm" />
              <div className="min-w-0 text-sm">
                <p className="truncate font-semibold text-text-primary">{official ? t("officialName") : model.authorName}</p>
                <p className="text-xs text-text-secondary">{t("now")}</p>
              </div>
            </div>
            {/* Resmî duyuru, kategori ve oyun rozetleri gerçek haber kartıyla aynı yerde; hiçbiri yoksa satır çizilmez. */}
            {official || model.categories.length > 0 || model.gameTitle ? (
              <div className="flex flex-wrap items-center gap-1.5">
                {official ? <TypeBadge type={model.type} /> : null}
                {model.categories.slice(0, LIMITS.cardCategories).map((label) => (
                  <Chip key={label} tone="brand">
                    {label}
                  </Chip>
                ))}
                {model.gameTitle ? (
                  <Chip>
                    <Icon name="gamepad" className="size-3.5" />
                    <span className="max-w-40 truncate">{model.gameTitle}</span>
                  </Chip>
                ) : null}
              </div>
            ) : null}
          </header>

          {empty ? (
            <p className="mt-4 text-sm text-text-secondary">{t("empty")}</p>
          ) : (
            <>
              <h3 className="mt-4 font-display text-xl font-semibold leading-snug text-text-primary text-balance wrap-break-word">
                {model.text.title.trim() || t("untitled")}
              </h3>
              {model.text.summary.trim() ? (
                <p className="mt-3 whitespace-pre-line wrap-break-word text-[0.9375rem] leading-7 text-text-primary">{model.text.summary}</p>
              ) : null}
            </>
          )}
          {model.images.length > 0 ? (
            <div className="mt-4">
              <ContentGallery images={model.images} label={t("gallery", { count: model.images.length })} />
            </div>
          ) : null}
          {model.text.body.trim() ? <BodyText body={model.text.body} size="compact" className="mt-4" /> : null}
        </article>
      </div>
    </section>
  );
}
