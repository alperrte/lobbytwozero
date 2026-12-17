"use client";

import { useTranslations } from "next-intl";
import { useSession } from "@/features/auth";
import { useUnreadTotal } from "../hooks/use-unread-total";
import { UnreadBadge } from "./message-parts";

/** Kenar menüsündeki "Mesajlar" öğesinin okunmamış rozeti (MSG-13). Misafirde istek atılmaz. */
export function MessagesNavBadge() {
  const session = useSession();
  const count = useUnreadTotal(session.status === "authenticated");
  const t = useTranslations("Messaging.list");
  return <UnreadBadge count={count} label={t("unread", { count: count >= 100 ? "99+" : count })} />;
}
