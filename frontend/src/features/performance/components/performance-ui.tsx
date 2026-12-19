"use client";

import { useTranslations } from "next-intl";
import { hardwareButtonClass } from "@/features/hardware";
import { ApiHttpError } from "@/shared/lib/api/client";

export const panel = "rounded-panel border border-border bg-surface p-5 sm:p-6";
/** Performance düğmeleri Hardware'in tek düğme sistemini kullanır (12px yuvarlak, 44px). */
export const control = hardwareButtonClass();

export function PerformanceLoading() {
  const t = useTranslations("Performance");
  return <p role="status" className={panel}>{t("loading")}</p>;
}

export function PerformanceError({ error, retry }: { error: unknown; retry?: () => void }) {
  const t = useTranslations("Performance");
  if (!error) return null;
  const status = error instanceof ApiHttpError ? error.status : 0;
  const key = [400, 401, 403, 404, 409, 422, 429, 500, 503].includes(status) ? String(status) : status >= 500 ? "500" : "network";
  return <div role="alert" className={panel}>
    <p>{t(`errors.${key}`)}</p>
    {retry && status !== 401 && status !== 403 ? <button className={`${control} mt-3`} onClick={retry}>{t("retry")}</button> : null}
  </div>;
}
