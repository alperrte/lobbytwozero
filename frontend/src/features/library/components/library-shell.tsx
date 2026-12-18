"use client";

import type { ReactNode } from "react";
import { useTranslations } from "next-intl";
import { useRequireSession } from "@/features/auth";
import { Link } from "@/shared/lib/i18n/navigation";
import { buttonClass } from "@/shared/components/ui/button-styles";
import type { AppPathname } from "@/shared/lib/i18n/routing";
import { LibraryLoading } from "./library-status";

export type LibrarySection = "all" | "add" | "profile";
export const libraryPaths = { all: "/library" } as const satisfies Record<string, AppPathname>;

export function LibraryBoundary({ children }: { children: ReactNode }) {
  const session = useRequireSession();
  if (session.status !== "authenticated") return <LibraryLoading />;
  return <div key={session.me.accountId}>{children}</div>;
}

export function LibraryShell({ section, children }: { section: LibrarySection; children: ReactNode }) {
  const t = useTranslations("Library");
  const centered = section === "add";
  return <div className="space-y-6 sm:space-y-8">
    <header className={`flex flex-wrap items-center gap-4 ${centered ? "justify-center text-center" : "justify-between"}`}>
      <h1 className="font-display text-3xl font-semibold text-balance sm:text-4xl">{t(`titles.${section}`)}</h1>
      {section === "all" && <Link href="/library/add" className={buttonClass("primary")}>{t("addGame")}</Link>}
    </header>
    <nav aria-label={t("navigation")} className={`flex flex-wrap gap-1 border-b border-border pb-3 ${centered ? "justify-center" : ""}`}>
      {Object.entries(libraryPaths).map(([key, href]) => <Link key={key} href={href} aria-current={key === section ? "page" : undefined} className={`${buttonClass("ghost")} ${key === section ? "bg-surface-elevated text-brand-text" : ""}`}>{t(`tabs.${key}`)}</Link>)}
    </nav>
    {children}
  </div>;
}
