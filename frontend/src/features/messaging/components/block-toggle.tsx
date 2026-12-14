"use client";

import { useEffect, useState } from "react";
import { useTranslations } from "next-intl";
import { getRelationship, socialApi } from "@/features/social";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import type { UserId } from "../types/messaging.types";

/**
 * Sohbet ayrıntılarından engelleme / engeli kaldırma (social-service). Yalnız oturum sahibinin koyduğu engel görünür;
 * karşı tarafın engeli sızdırılmaz. Durum okunamazsa yanlış bir eylem sunmamak için düğme çizilmez.
 */
export function BlockToggle({ userId, name }: Readonly<{ userId: UserId; name: string }>) {
  const t = useTranslations("Messaging");
  const [state, setState] = useState<{ userId: UserId; blocked: boolean } | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<"blocked" | "unblocked" | "failed" | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    getRelationship(userId, controller.signal).then(
      (relationship) => setState({ userId, blocked: relationship.status === "BLOCKED" }),
      () => undefined
    );
    return () => controller.abort();
  }, [userId]);

  if (!state || state.userId !== userId) return null;
  const { blocked } = state;

  async function apply() {
    setBusy(true);
    setNotice(null);
    try {
      if (blocked) await socialApi.unblockUser(userId);
      else await socialApi.blockUser(userId);
      setState({ userId, blocked: !blocked });
      setNotice(blocked ? "unblocked" : "blocked");
    } catch {
      setNotice("failed");
    } finally {
      setBusy(false);
      setConfirming(false);
    }
  }

  return (
    <div className="space-y-1">
      <button type="button" onClick={() => setConfirming(true)} className={buttonClass("secondary", "md", "w-full text-brand-text")}>
        {blocked ? t("details.unblock") : t("details.block")}
      </button>
      {notice === "failed" ? (
        <p role="alert" className="text-sm text-brand-text">{t("details.blockFailed")}</p>
      ) : notice ? (
        <p role="status" className="text-sm text-text-secondary">
          {t(notice === "blocked" ? "details.blockDone" : "details.unblockDone", { name })}
        </p>
      ) : null}
      {confirming ? (
        <ConfirmDialog
          title={t(blocked ? "details.unblockTitle" : "details.blockTitle", { name })}
          description={t(blocked ? "details.unblockBody" : "details.blockBody")}
          confirmLabel={blocked ? t("details.unblock") : t("details.block")}
          cancelLabel={t("dialog.cancel")}
          tone={blocked ? undefined : "danger"}
          busy={busy}
          onConfirm={() => void apply()}
          onCancel={() => setConfirming(false)}
        />
      ) : null}
    </div>
  );
}
