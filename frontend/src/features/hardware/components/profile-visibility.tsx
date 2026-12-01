"use client";
import { useState } from "react";
import { useTranslations } from "next-intl";
import { Select } from "@/shared/components/ui/select";
import { hardwareApi } from "../services/hardware-api";
import { useHardwareMutation, useHardwareQuery } from "../hooks/use-hardware-query";
import type { Visibility } from "../types/hardware";
import { Field, HardwareError, HardwareLoading, HardwareSuccess, panel, primaryButton } from "./hardware-ui";

const visibilities: readonly Visibility[] = ["PRIVATE", "FRIENDS", "PUBLIC"];

/** Bilgisayar görünürlüğü: tek ayar. Alan ve kategori bazlı mevcut tercihler olduğu gibi korunur. */
export function ProfileVisibility({ profileId, onSaved }: { profileId: string; onSaved: () => void }) {
  const t = useTranslations("Hardware");
  const result = useHardwareQuery(`privacy:${profileId}`, (signal) => hardwareApi.privacy(profileId, signal));
  const mutation = useHardwareMutation(() => { result.reload(); onSaved(); });
  const [choice, setChoice] = useState<Visibility>();
  const current = result.data?.visibility;
  const value = choice ?? current;

  return <section aria-labelledby="profile-visibility-title" className={`${panel} space-y-4 p-5 sm:p-6`} data-testid="profile-visibility">
    <div>
      <h2 id="profile-visibility-title" className="font-display text-lg font-semibold">{t("workshop.visibility.title")}</h2>
      <p className="mt-1 text-sm leading-6 text-text-secondary">{t("workshop.visibility.description")}</p>
    </div>
    {result.loading && !result.data ? <HardwareLoading /> : null}
    <HardwareError error={result.error} retry={result.reload} />
    {result.data && value ? <form className="flex flex-wrap items-end gap-3" onSubmit={async (event) => {
      event.preventDefault();
      const { profileVersion, fields, categories } = result.data!;
      const saved = await mutation.run(() => hardwareApi.savePrivacy(profileId, { profileVersion, visibility: value, fields, categories }));
      if (saved) setChoice(undefined);
    }}>
      <div className="w-full max-w-xs">
        <Field label={t("privacy.profileVisibility")}>
          <Select value={value} onChange={(next) => setChoice(next as Visibility)} options={visibilities.map((item) => ({ value: item, label: t(`visibility.${item}`) }))} />
        </Field>
      </div>
      <button className={primaryButton} disabled={mutation.pending || mutation.requiresReview || value === current}>{t(mutation.pending ? "common.saving" : "common.save")}</button>
    </form> : null}
    <HardwareError error={mutation.error} />
    {mutation.success ? <HardwareSuccess>{t("common.saved")}</HardwareSuccess> : null}
  </section>;
}
