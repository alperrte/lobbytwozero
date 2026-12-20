"use client";

import { useSession } from "@/features/auth";

export type Viewer = {
  status: "loading" | "guest" | "authenticated";
  accountId: string | null;
  /** Yalnız arayüz ipucu. Oluşturma `PLAYER`/`MODERATOR`/`ADMIN` rolüne açıktır (KD-1); son karar event-service'tedir. */
  canCreate: boolean;
  /** Katılımcı listesini kayıtlı olmasa da okuyabilir (`MODERATOR`/`ADMIN`). Yönetim (iptal/düzenleme) yetkisi DEĞİLDİR. */
  isStaff: boolean;
};

/** Oturum rollerini görünürlük kararlarına dönüştürür. Sunucu her işlem için yetkiyi ayrıca denetler. */
export function useViewer(): Viewer {
  const session = useSession();
  if (session.status !== "authenticated") return { status: session.status, accountId: null, canCreate: false, isStaff: false };
  const roles = session.me.roles;
  const isStaff = roles.includes("MODERATOR") || roles.includes("ADMIN");
  return { status: "authenticated", accountId: session.me.accountId, canCreate: isStaff || roles.includes("PLAYER"), isStaff };
}
