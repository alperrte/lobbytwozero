"use client";
import { useEffect } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";

/** Kısa süreli durum bildirimi (role=status); `onDone` süre dolunca çağrılır. Başarısızlıklar bununla maskelenmez. */
export function DealToast({ message, onDone, durationMs = 5000 }: { message: string; onDone: () => void; durationMs?: number }) {
  const t = useTranslations("Hardware");
  useEffect(() => {
    const timer = setTimeout(onDone, durationMs);
    return () => clearTimeout(timer);
  }, [message, onDone, durationMs]);
  return <div role="status" className="fixed inset-x-4 bottom-4 z-50 mx-auto flex max-w-md items-center gap-3 rounded-panel border border-border bg-surface-elevated px-4 py-3 text-sm shadow-lg sm:inset-x-auto sm:end-6">
    <Icon name="check" className="size-4 shrink-0 text-success" />
    <span className="min-w-0 flex-1 break-words">{message}</span>
    <button type="button" className="min-h-8 px-2 text-xs underline" onClick={onDone}>×<span className="sr-only">{t("common.close")}</span></button>
  </div>;
}
