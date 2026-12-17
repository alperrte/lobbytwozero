"use client";

import type { ReactNode } from "react";
import { useSession } from "@/features/auth";

/**
 * Hero alanı oturuma göre seçilir. Hero sunucuda üretilir (indekslenebilir ilk HTML, misafir görünümü); oturum
 * doğrulanınca girişli kullanıcı için kişisel şeride geçilir. Oturum yüklenirken misafir görünümü kalır.
 */
export function HomeTop({ guest, member }: { guest: ReactNode; member: ReactNode }) {
  const session = useSession();
  return session.status === "authenticated" ? member : guest;
}

/** İçerik yalnız misafire gösterilir (ör. kapanıştaki kayıt çağrısı). */
export function GuestOnly({ children }: { children: ReactNode }) {
  const session = useSession();
  return session.status === "authenticated" ? null : children;
}

/** İçerik yalnız oturumu doğrulanmış kullanıcıya gösterilir (kişisel veri çeken bölümler yüklenmeden istek atmaz). */
export function MemberOnly({ children }: { children: ReactNode }) {
  const session = useSession();
  return session.status === "authenticated" ? children : null;
}
