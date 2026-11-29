import type { IconName } from "@/shared/components/ui/icons";
import type { DealCategory } from "../types/hardware";

/** Kampanya kategorisi → mevcut ikon seti (yeni ikon paketi eklenmez). */
export const dealCategoryIcon: Record<DealCategory, IconName> = {
  HARDWARE: "cpu",
  SOFTWARE: "desktop",
  GAMES: "gamepad",
  PHONES_TABLETS: "panel",
  CLOTHING: "tag",
  GROCERY: "pin",
  HOME: "home",
  SERVICES: "settings",
  OTHER: "sparkles"
};
