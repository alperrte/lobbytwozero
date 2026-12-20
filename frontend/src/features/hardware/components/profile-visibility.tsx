"use client";
import { useId, useState } from "react";
import { useTranslations } from "next-intl";
import { Icon } from "@/shared/components/ui/icons";
import { Select } from "@/shared/components/ui/select";
import { hardwareApi } from "../services/hardware-api";
import { useHardwareMutation, useHardwareQuery } from "../hooks/use-hardware-query";
import type { Visibility } from "../types/hardware";
import { ovalButtonClass } from "@/shared/components/ui/button-styles";
import { HardwareError } from "./hardware-ui";

const visibilities: readonly Visibility[] = ["PRIVATE", "FRIENDS", "PUBLIC"];

/**
 * Bilgisayar görünürlüğü: "Bilgisayar Bilgilerim" başlığında tek ayar; alan ve kategori tercihleri olduğu gibi korunur.
 * Sorgu profil sürümüne bağlıdır: atölyedeki her kayıt sürümü artırdığı için kayıt isteği hep güncel `profileVersion`
 * ile gider. Yeni sürüm okunurken önceki değer görünür kalır, kaydet düğmesi pasif olur. `onSaved` her denemeden sonra
 * çağrılır; başarılı kayıtta sunucunun yazdığı yeni profil sürümünü taşır.
 */
export function ProfileVisibility({ profileId, profileVersion, onSaved }: { profileId: string; profileVersion: number; onSaved: (savedVersion?: number) => void }) {
  const t = useTranslations("Hardware");
  const id = useId();
  const result = useHardwareQuery(`privacy:${profileId}:${profileVersion}`, (signal) => hardwareApi.privacy(profileId, signal), true, `privacy:${profileId}`);
  const mutation = useHardwareMutation(() => result.reload());
  const [choice, setChoice] = useState<Visibility>();
  const current = result.data?.visibility;
  const value = choice ?? current;
  const fresh = !result.loading && result.data?.profileVersion === profileVersion;

  return <form data-testid="profile-visibility" className="flex flex-wrap items-center gap-2" onSubmit={async (event) => {
    event.preventDefault();
    if (!result.data || !value) return;
    const { profileVersion: version, fields, categories } = result.data;
    const saved = await mutation.run(() => hardwareApi.savePrivacy(profileId, { profileVersion: version, visibility: value, fields, categories }));
    if (saved) setChoice(undefined);
    onSaved(saved?.profileVersion);
  }}>
    <label htmlFor={id} className="text-sm font-medium text-text-secondary">{t("privacy.profileVisibility")}</label>
    <div className="w-36"><Select id={id} value={value} disabled={!result.data} onChange={(next) => setChoice(next as Visibility)}
      options={visibilities.map((item) => ({ value: item, label: t(`visibility.${item}`) }))} /></div>
    <button className={ovalButtonClass({ variant: "primary", size: "compact" })} aria-busy={mutation.pending}
      disabled={!fresh || mutation.pending || mutation.requiresReview || value === current}>{t(mutation.pending ? "common.saving" : "common.save")}</button>
    {mutation.success && choice === undefined ? <p role="status" className="inline-flex items-center gap-1.5 text-sm font-medium text-success">
      <Icon name="check" className="size-4" />{t("common.saved")}
    </p> : null}
    {result.error || mutation.error ? <div className="w-full">
      <HardwareError error={result.error} retry={result.reload} />
      <HardwareError error={mutation.error} />
    </div> : null}
  </form>;
}
