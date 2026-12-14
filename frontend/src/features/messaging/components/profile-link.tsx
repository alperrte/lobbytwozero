import type { ReactNode } from "react";
import { useTranslations } from "next-intl";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import type { PersonView } from "../hooks/use-people";

/** Kişinin herkese açık profiline bağlantı. Silinmiş hesabın profili yoktur; içerik düz çizilir. */
export function ProfileLink({ person, className, children }: Readonly<{ person: PersonView; className?: string; children: ReactNode }>) {
  const t = useTranslations("Messaging.person");
  if (person.deleted) return <span className={className}>{children}</span>;
  return (
    <Link
      href={{ pathname: "/players/[userId]", params: { userId: person.userId } }}
      title={t("openProfile", { name: person.name })}
      className={cn("rounded-sm hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus", className)}
    >
      {children}
    </Link>
  );
}
