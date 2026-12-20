"use client";

import { useSession } from "@/features/auth";

/** Oturumdaki görüntüleyen: durum, hesap kimliği (sahiplik karşılaştırması) ve moderatör ipucu. */
export type Viewer = {
  status: "loading" | "guest" | "authenticated";
  accountId: string | null;
  /** Yalnız arayüz ipucu: moderatör/yönetici eylemlerini göstermek içindir. Yetki kararı sunucudadır. */
  canModerate: boolean;
};

/**
 * Ortak oturumdan (`features/auth`) görüntüleyeni türetir. Misafir ve yükleniyor durumunda `accountId` null ve
 * `canModerate` false'tur; MODERATOR ya da ADMIN rolü `canModerate` yapar (yalnız arayüz ipucu, karar sunucudadır).
 */
export function useViewer(): Viewer {
  const session = useSession();
  if (session.status !== "authenticated") {
    return { status: session.status, accountId: null, canModerate: false };
  }
  return {
    status: "authenticated",
    accountId: session.me.accountId,
    canModerate: session.me.roles.some((role) => role === "MODERATOR" || role === "ADMIN")
  };
}
