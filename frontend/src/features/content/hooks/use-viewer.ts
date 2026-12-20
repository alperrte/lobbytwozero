"use client";

import { useSession } from "@/features/auth";

/** Oturumdan türetilen izleyici özeti; yetki alanları yalnız arayüz ipucudur, karar her zaman content-service'tedir. */
export type Viewer = {
  status: "loading" | "guest" | "authenticated";
  accountId: string | null;
  /** Yalnız arayüz ipucu (düğmeleri göstermek için). Yetki kararı her zaman content-service'tedir. */
  isAdmin: boolean;
  /** Başkasının yorumunu silme düğmesini gösterir (`MODERATOR` ya da `ADMIN`); asıl denetim sunucudadır. */
  canModerate: boolean;
};

/** Oturum durumunu içerik ekranlarının ihtiyacı olan alanlara indirger; oturum yokken kimlik ve rol alanları boştur. */
export function useViewer(): Viewer {
  const session = useSession();
  if (session.status !== "authenticated") {
    return { status: session.status, accountId: null, isAdmin: false, canModerate: false };
  }
  const roles = session.me.roles;
  const isAdmin = roles.includes("ADMIN");
  return { status: "authenticated", accountId: session.me.accountId, isAdmin, canModerate: isAdmin || roles.includes("MODERATOR") };
}
