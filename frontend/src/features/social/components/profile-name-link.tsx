import type { ReactNode } from "react";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";

/** Kişi adından herkese açık oyuncu profiline bağlantı. `className` ile tıklama alanı genişletilebilir. */
export function ProfileNameLink({ userId, className, children }: Readonly<{ userId: string; className?: string; children: ReactNode }>) {
  return (
    <Link
      href={{ pathname: "/players/[userId]", params: { userId } }}
      className={cn("rounded-sm hover:text-brand-text focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus", className)}
    >
      {children}
    </Link>
  );
}
