import type { ReactNode } from "react";
import { cn } from "@/shared/utils/cn";
import { panelSurfaceClass } from "./styles";

/** Çeviri ve hata politikası çağırana ait olan durum yüzeyi. */
export function StatusPanel({ role, children, className }: {
  role: "status" | "alert";
  children: ReactNode;
  className?: string;
}) {
  return <div role={role} className={cn(panelSurfaceClass, className)}>{children}</div>;
}
