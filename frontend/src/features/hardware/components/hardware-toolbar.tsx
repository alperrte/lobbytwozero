"use client";
import type { ReactNode } from "react";
import { CatalogIcon } from "./catalog-icons";
import { hardwareButtonClass } from "./hardware-button";

export type HardwareToolbarFilter = {
  /** Filtre panelinin açık olup olmadığı; çağıran tutar, böylece alan değerleri açılıp kapanmayla kaybolmaz. */
  open: boolean;
  onToggle: () => void;
  /** Panelin `id` değeri; düğmenin `aria-controls` hedefidir. */
  panelId: string;
  label: string;
  /** Etkin filtre sayısı; 0 ise rozet görünmez. */
  count?: number;
};

/**
 * Hardware liste ekranlarının ortak araç çubuğu: solda "Filtreler" düğmesi ve arama, sağda görünüm seçici ile isteğe bağlı
 * ek eylemler. Filtre paneli çubuğun hemen altında, tam genişlikte, normal akışta açılır (`grid-template-rows` 0fr → 1fr);
 * kapalıyken `inert` + `aria-hidden` + `visibility:hidden` olduğundan içindeki alanlara odaklanılamaz. Hareket azaltma
 * tercihinde geçiş yoktur. Panel içeriği kapalıyken de bağlı kalır, bu yüzden form durumu korunur.
 * Katalog ve Kampanyalar bu bileşeni ortak kullanır; yalnız slotları doldurur.
 */
export function HardwareToolbar({ filter, search, views, actions, panel }: {
  filter: HardwareToolbarFilter;
  search: ReactNode;
  views?: ReactNode;
  actions?: ReactNode;
  panel?: ReactNode;
}) {
  const hasRight = Boolean(views || actions);
  return <div data-testid="hardware-toolbar">
    <div className="flex flex-wrap items-center gap-3">
      <div className="flex min-w-0 flex-1 basis-72 items-center gap-3">
        <button type="button" className={hardwareButtonClass({ size: "compact", className: "shrink-0 aria-expanded:border-primary aria-expanded:text-brand-text" })} aria-expanded={filter.open} aria-controls={filter.panelId} onClick={filter.onToggle}>
          <CatalogIcon name="filter" className="size-4" />
          <span>{filter.label}</span>
          {filter.count ? <b className="inline-flex h-5 min-w-5 items-center justify-center rounded-full bg-primary px-1.5 text-xs font-bold text-primary-foreground">{filter.count}</b> : null}
        </button>
        <div className="min-w-0 flex-1 sm:max-w-sm">{search}</div>
      </div>
      {/* 320px gibi dar ekranda eylem ve görünüm seçici yan yana sığmaz; taşmak yerine sağa yaslı alt satıra iner. */}
      {hasRight ? <div className="ms-auto flex min-w-0 flex-wrap items-center justify-end gap-3">
        {actions}
        {views}
      </div> : null}
    </div>
    {panel ? <div
      id={filter.panelId}
      aria-hidden={!filter.open}
      inert={!filter.open}
      data-state={filter.open ? "open" : "closed"}
      className={`grid transition-[grid-template-rows,opacity,visibility] duration-200 ease-out motion-reduce:transition-none ${filter.open ? "visible grid-rows-[1fr] opacity-100" : "invisible grid-rows-[0fr] opacity-0"}`}
    >
      <div className="min-h-0 overflow-hidden">{panel}</div>
    </div> : null}
  </div>;
}
