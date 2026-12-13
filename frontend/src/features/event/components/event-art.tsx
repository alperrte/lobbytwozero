"use client";

import Image from "next/image";
import { useState, type ReactNode, type SVGProps } from "react";
import { Icon, type IconName } from "@/shared/components/ui/icons";
import { cn } from "@/shared/utils/cn";
import type { EventType } from "../types/event.types";
import "./event.css";

/*
 * Etkinlik görselleri. Oyun bağlantısı olan etkinlikte Game Service kapağı kullanılır; kapak yoksa ya da açılmazsa etkinlik
 * türünün sahne görseli (`ltz-evt-arena` + tür amblemi) çizilir. Harici stok görsel ya da görsel bağımlılığı yoktur.
 */

const TYPE_ICON_NAME: Record<Exclude<EventType, "TOURNAMENT">, IconName> = {
  GAME_NIGHT: "gamepad",
  COMMUNITY: "users",
  POLL: "chart",
  OTHER: "calendar"
};

/** Tür ikonu. Turnuva için ortak ikon setinde kupa yoktur; aynı çizgi diliyle (kare uç, 24'lük ızgara) burada çizilir. */
export function TypeIcon({ type, className, ...props }: { type: EventType; className?: string } & Omit<SVGProps<SVGSVGElement>, "type" | "name">) {
  if (type !== "TOURNAMENT") return <Icon name={TYPE_ICON_NAME[type]} className={className} {...props} />;
  return (
    <svg
      viewBox="0 0 24 24"
      width="20"
      height="20"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.75"
      strokeLinecap="square"
      strokeLinejoin="miter"
      aria-hidden="true"
      focusable="false"
      className={className}
      {...props}
    >
      <path d="M7 4h10v5a5 5 0 0 1-10 0zM7 6H4v2a4 4 0 0 0 3.5 4M17 6h3v2a4 4 0 0 1-3.5 4M12 14v3M8.5 20h7M9.5 17h5v3h-5z" />
    </svg>
  );
}

/** Sahne katmanları: ışık şeritleri ve perspektif zemin. Ebeveyn `ltz-evt-arena` sınıfını taşır. */
export function ArenaLayers() {
  return (
    <>
      <span aria-hidden="true" className="ltz-evt-arena-beams" />
      <span aria-hidden="true" className="ltz-evt-arena-floor" />
    </>
  );
}

/** Kaide üzerinde parlayan tür amblemi. Dekoratiftir; anlamı yanındaki tür rozeti taşır. */
export function TypeEmblem({ type, size = "md" }: { type: EventType; size?: "sm" | "md" | "lg" }) {
  return (
    <span aria-hidden="true" className="flex flex-col items-center">
      <TypeIcon
        type={type}
        strokeWidth={size === "lg" ? 1.1 : 1.3}
        className={cn("ltz-evt-emblem", size === "sm" ? "size-12" : size === "md" ? "size-16" : "size-28 sm:size-32")}
      />
      <span className={cn("ltz-evt-podium mt-1 block", size === "sm" ? "h-2 w-16" : size === "md" ? "h-2.5 w-24" : "h-4 w-44 sm:w-52")} />
    </span>
  );
}

function safeCover(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    return new URL(url).protocol === "https:" ? url : null;
  } catch {
    return null;
  }
}

/**
 * Etkinlik kapağı. `coverUrl` Game Service'ten gelir (yalnız https). Görsel yüklenemezse kırık görsel yerine sahne görseli
 * çizilir. Kapak dekoratiftir (`alt=""`): başlık ve oyun adı her zaman metin olarak yanında yazılıdır.
 */
export function EventCover({
  type,
  coverUrl,
  className,
  emblem = "md",
  priority = false,
  sizes = "(min-width: 1280px) 30vw, (min-width: 640px) 50vw, 100vw",
  children
}: {
  type: EventType;
  coverUrl: string | null | undefined;
  className?: string;
  emblem?: "sm" | "md" | "lg" | "none";
  priority?: boolean;
  sizes?: string;
  children?: ReactNode;
}) {
  const safe = safeCover(coverUrl);
  const [failed, setFailed] = useState<string>();
  const show = safe !== null && failed !== safe;
  return (
    <div data-type={type} className={cn("relative overflow-hidden", show ? "bg-surface-elevated" : "ltz-evt-arena", className)}>
      {show ? (
        <Image
          unoptimized
          src={safe}
          alt=""
          fill
          sizes={sizes}
          referrerPolicy="no-referrer"
          loading={priority ? "eager" : "lazy"}
          onError={() => setFailed(safe)}
          className="object-cover"
        />
      ) : (
        <>
          <ArenaLayers />
          {emblem !== "none" ? (
            <span className="absolute inset-0 flex items-center justify-center pb-3">
              <TypeEmblem type={type} size={emblem} />
            </span>
          ) : null}
        </>
      )}
      {children}
    </div>
  );
}

/**
 * Etkinlikler banner'ı: sahne görseli üzerinde başlık ve kısa açıklama. Sağdaki kupa kaidesi dekoratiftir; sahte istatistik,
 * öne çıkan etkinlik ya da canlı sayaç içermez.
 */
export function EventHero({ title, description, children }: { title: string; description: string; children?: ReactNode }) {
  return (
    <header className="ltz-evt-arena ltz-evt-clip mb-5 rounded-panel border border-stage-border">
      <ArenaLayers />
      <div className="relative grid min-h-52 items-end gap-6 p-5 sm:min-h-60 sm:p-8 md:grid-cols-[minmax(0,1fr)_auto] lg:min-h-64 lg:px-10">
        <div className="max-w-2xl">
          <span aria-hidden="true" className="mb-4 block h-1 w-12 bg-primary" />
          <h1 className="font-display text-4xl leading-none font-extrabold tracking-tight text-on-stage uppercase sm:text-5xl lg:text-6xl">{title}</h1>
          <p className="mt-3 max-w-xl text-base leading-7 text-on-stage-muted sm:text-lg">{description}</p>
          {children ? <div className="mt-5 flex flex-wrap gap-3">{children}</div> : null}
        </div>
        <div className="hidden pe-6 md:block lg:pe-16">
          <TypeEmblem type="TOURNAMENT" size="lg" />
        </div>
      </div>
    </header>
  );
}
