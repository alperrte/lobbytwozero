import type { ReactNode } from "react";
import { cn } from "@/shared/utils/cn";

/** Geniş tablo ve grafiklerin dar ekranda klavyeyle kaydırılmasını sağlar. */
export function ScrollRegion({ label, children, className }: {
  label: string;
  children: ReactNode;
  className?: string;
}) {
  return <div role="region" aria-label={label} tabIndex={0} className={cn(
    "overflow-x-auto focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
    className
  )}>{children}</div>;
}
