"use client";

import { useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { Link } from "@/shared/lib/i18n/navigation";
import type { AuthorProfile } from "../hooks/use-author-profiles";

const focusRing = "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/**
 * Yazar satırı (avatar + görünen ad + @kullanıcı adı). Ad ve kullanıcı adı KULLANICI İÇERİĞİDİR: düz metin çizilir.
 * Kart yoksa (gizli, engelli, silinmiş, yasaklı, bulunamadı ya da toplu uç hatası) neden ayrıştırılmadan yalnız nötr
 * "Silinmiş veya erişilemeyen kullanıcı" etiketi ve varsayılan avatar gösterilir; profil bağlantısı ve kimlik metni VERİLMEZ.
 * `resolved` false iken iskelet çizilir. `own` kendi yazını işaretler ve bağlantıyı kendi profiline yönlendirir.
 * Kampanya yorumları gibi başka yazar listelerinde de aynen kullanılır.
 */
export function AuthorByline({ profile, resolved, own = false }: { profile: AuthorProfile | undefined; resolved: boolean; own?: boolean }) {
  const t = useTranslations("Hardware.author");
  if (!resolved) {
    return <span aria-hidden="true" data-testid="author-skeleton" className="inline-flex items-center gap-3 motion-safe:animate-pulse">
      <span className="size-10 rounded-full bg-surface-elevated" />
      <span className="h-4 w-28 rounded-control bg-surface-elevated" />
    </span>;
  }
  const displayName = profile?.displayName?.trim() || null;
  const username = profile?.username?.trim() || null;
  if (!profile || (!displayName && !username)) {
    return <span className="inline-flex min-w-0 items-center gap-3">
      <Avatar seed="unavailable-author" size="sm" />
      <span className="min-w-0 text-sm font-semibold text-text-secondary">{t("unavailable")}</span>
    </span>;
  }
  const href = own ? ({ pathname: "/profile" } as const) : ({ pathname: "/players/[userId]", params: { userId: profile.userId } } as const);
  return <Link href={href} className={`inline-flex min-w-0 items-center gap-3 rounded-control hover:underline underline-offset-2 ${focusRing}`}>
    <Avatar seed={profile.userId} imageUrl={profile.avatarUrl} name={displayName ?? username ?? undefined} size="sm" />
    <span className="flex min-w-0 flex-col leading-tight">
      <span className="truncate text-sm font-semibold text-text-primary">{displayName ?? `@${username}`}</span>
      {displayName && username ? <span className="truncate text-xs text-text-secondary">@{username}</span> : null}
    </span>
  </Link>;
}
