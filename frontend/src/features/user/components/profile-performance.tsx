"use client";

import { useState } from "react";
import { MyExperiences } from "@/features/performance/components/my-experiences";

/** Profil > Performans: kullanıcının paylaştığı performans deneyimleri (düzenle, yayından kaldır, sil). Veri Performance servisindedir. */
export function ProfilePerformance({ accountId }: { accountId: string }) {
  const [revision, setRevision] = useState(0);
  return <MyExperiences accountId={accountId} revision={revision} onChanged={() => setRevision((value) => value + 1)} />;
}
