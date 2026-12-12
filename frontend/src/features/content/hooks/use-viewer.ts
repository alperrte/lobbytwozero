"use client";

import { useSession } from "@/features/auth";

export type Viewer = {
  status: "loading" | "guest" | "authenticated";
  accountId: string | null;
  /** Yalnız arayüz ipucu (düğmeleri göstermek için). Yetki kararı her zaman content-service'tedir. */
  isAdmin: boolean;
  /** Moderasyon geçmişini okuyabilir (`MODERATOR` ya da `ADMIN`). */
  canModerate: boolean;
};

export function useViewer(): Viewer {
  const session = useSession();
  if (session.status !== "authenticated") {
    return { status: session.status, accountId: null, isAdmin: false, canModerate: false };
  }
  const roles = session.me.roles;
  const isAdmin = roles.includes("ADMIN");
  return { status: "authenticated", accountId: session.me.accountId, isAdmin, canModerate: isAdmin || roles.includes("MODERATOR") };
}
