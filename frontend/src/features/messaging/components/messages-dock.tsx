"use client";

import { useEffect, useSyncExternalStore } from "react";
import dynamic from "next/dynamic";
import { useSession } from "@/features/auth";
import { usePathname } from "@/shared/lib/i18n/navigation";
import { emptyDock, readDock, rememberReturnPath, subscribeDock } from "../services/dock-store";

const DockPanels = dynamic(() => import("./messages-dock-panels").then((module) => module.DockPanels), { ssr: false });

/**
 * Küçültülen sohbetlerin her sayfada duran çubuğu (yalnız geniş ekran). Mesajlar sayfasında çizilmez; o sayfanın kendi
 * canlı akışı vardır. Küçültülmüş sohbet yoksa mesajlaşma kodu yüklenmez ve istek atılmaz.
 */
export function MessagesDock() {
  const session = useSession();
  const pathname = usePathname();
  const meId = session.status === "authenticated" ? session.me.accountId : null;
  const chats = useSyncExternalStore(subscribeDock, () => (meId ? readDock(meId) : emptyDock()), emptyDock);
  const onMessages = pathname === "/messages";

  useEffect(() => {
    if (!onMessages) rememberReturnPath(window.location.pathname + window.location.search);
  }, [onMessages, pathname]);

  if (!meId || onMessages || chats.length === 0) return null;
  return <DockPanels meId={meId} chats={chats} />;
}
