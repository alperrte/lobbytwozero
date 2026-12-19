import type { ReactNode } from "react";
import { cn } from "@/shared/utils/cn";
import { Icon } from "./icons";

/** Alanın aria-describedby ile işaretleyebileceği hata metni. */
export function FieldError({ id, children, announcement, icon = false }: {
  id: string;
  children: ReactNode;
  announcement?: "alert";
  icon?: boolean;
}) {
  return <p id={id} role={announcement} className={cn("mt-1.5 text-sm text-brand-text", icon && "flex items-start gap-1.5")}>
    {icon ? <><Icon name="info" className="mt-0.5 size-4 shrink-0" /><span>{children}</span></> : children}
  </p>;
}
