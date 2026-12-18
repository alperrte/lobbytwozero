"use client";

import { MyExperiences } from "@/features/performance/components/my-experiences";

/** Profil > Performans Değerlendirmelerim: kullanıcının paylaştığı performans deneyimleri (düzenle, yayından kaldır, sil). Veri Performance servisindedir. */
export function ProfilePerformance({ accountId }: { accountId: string }) {
  return <MyExperiences accountId={accountId} />;
}
