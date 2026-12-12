"use client";

import { useState } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import type { ContentLocale, ContentType, LocaleText } from "../types/content.types";
import { BodyText } from "./content-detail-screen";
import { Chip, Cover, TypeBadge, panel } from "./content-ui";

type Device = "desktop" | "mobile";

export type PreviewModel = {
  type: ContentType;
  locale: ContentLocale;
  text: LocaleText;
  categories: string[];
  coverSrc: string | null;
  coverAlt: string;
  imageCount: number;
  gameTitle: string | null;
  authorName: string;
};

/**
 * Canlı önizleme (referans: "Resmî duyuru oluştur" sağ sütunu). Yazılan metin, ilk görsel ve etiketler yayımlanmış detay
 * sayfasının düzeniyle anında gösterilir; masaüstü/mobil seçimi yalnız önizleme genişliğini değiştirir. Önizleme salt
 * görüntüdür (bağlantı ya da düğme içermez) ve ekran okuyucuya tek bölge olarak sunulur.
 */
export function ContentPreview({ model }: { model: PreviewModel }) {
  const t = useTranslations("Content.preview");
  const [device, setDevice] = useState<Device>("desktop");
  const empty = !model.text.title.trim() && !model.text.summary.trim() && !model.text.body.trim();
  const mobile = device === "mobile";

  return (
    <section aria-labelledby="preview-title" className={cn(panel, "p-4")}>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <h2 id="preview-title" className="flex items-center gap-2 font-display text-base font-semibold text-text-primary">
          <Icon name="eye" className="size-4 text-brand-text" />
          {t("title")}
        </h2>
        <div role="group" aria-label={t("device")} className="inline-flex rounded-control border border-border p-0.5">
          {(["desktop", "mobile"] as const).map((value) => (
            <button
              key={value}
              type="button"
              aria-pressed={device === value}
              onClick={() => setDevice(value)}
              className={cn(
                "inline-flex min-h-9 items-center gap-1.5 rounded-control px-3 text-xs font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
                device === value ? "bg-primary text-primary-foreground" : "text-text-secondary hover:text-text-primary"
              )}
            >
              {t(value)}
            </button>
          ))}
        </div>
      </div>

      <div className={cn(mobile ? "ltz-device-mobile" : "rounded-panel border border-border")}>
        <div lang={model.locale} className={cn("max-h-[70vh] overflow-y-auto bg-background", mobile ? "p-4" : "p-5")} aria-label={t("region")} role="region" tabIndex={0}>
          {empty ? (
            <p className="py-12 text-center text-sm text-text-secondary">{t("empty")}</p>
          ) : (
            <article>
              <div className="mb-3 flex flex-wrap items-center gap-1.5">
                <TypeBadge type={model.type} />
                {model.categories.slice(0, 3).map((label) => (
                  <Chip key={label} tone="brand">
                    {label}
                  </Chip>
                ))}
                {model.gameTitle ? (
                  <Chip>
                    <Icon name="gamepad" className="size-3.5" />
                    {model.gameTitle}
                  </Chip>
                ) : null}
              </div>
              <h3 className={cn("font-display font-bold leading-tight text-text-primary text-balance wrap-break-word", mobile ? "text-2xl" : "text-3xl")}>
                {model.text.title.trim() || t("untitled")}
              </h3>
              {model.text.summary.trim() ? <p className="mt-3 whitespace-pre-line wrap-break-word text-base leading-relaxed text-text-secondary">{model.text.summary}</p> : null}
              <p className="mt-4 border-y border-border py-3 text-xs text-text-secondary">
                {model.type === "ANNOUNCEMENT" ? t("officialBy") : model.authorName}
              </p>
              {model.coverSrc ? (
                <div className="relative mt-4">
                  <Cover src={model.coverSrc} alt={model.coverAlt} className="aspect-video w-full rounded-panel object-contain" />
                  {model.imageCount > 1 ? (
                    <span className="absolute end-2 bottom-2 rounded-control bg-background/90 px-2 py-0.5 text-xs font-semibold text-text-primary">
                      {t("images", { count: model.imageCount })}
                    </span>
                  ) : null}
                </div>
              ) : null}
              {model.text.body.trim() ? <BodyText body={model.text.body} className={cn("mt-5", mobile ? "text-sm leading-7" : "")} /> : null}
            </article>
          )}
        </div>
      </div>
    </section>
  );
}
