"use client";

import { useId, useState } from "react";
import { MODERATION_REASON_MAX } from "@/features/community";
import { adminErrorMessage } from "../services/admin-errors";
import { errorClass, labelClass, outlineButton, primaryButton } from "./ui";

/** Forum yönetiminde gerekçeyle verilebilen işlemler (Community `POST /admin/forums/{id}/actions`). */
export type ForumAction = "HIDE" | "RESTORE";

const actionLabels: Record<ForumAction, string> = { HIDE: "Gizle", RESTORE: "Yeniden yayınla" };

/** Gerekçeli işlem formu; gerekçe Community denetim kaydına yazılır. */
export function ModerationForm<T>({
  actions,
  submit,
  onDone
}: {
  actions: ForumAction[];
  submit: (action: ForumAction, reason: string) => Promise<T>;
  onDone: (action: ForumAction, result: T) => void;
}) {
  const reasonId = useId();
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  async function run(action: ForumAction) {
    if (!reason.trim()) {
      setProblem("Gerekçe zorunludur.");
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      const result = await submit(action, reason.trim());
      setReason("");
      onDone(action, result);
    } catch (error) {
      setProblem(adminErrorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <label htmlFor={reasonId} className="flex flex-col gap-1 text-sm">
        <span className={labelClass}>Gerekçe (zorunlu, en fazla {MODERATION_REASON_MAX} karakter)</span>
        <textarea
          id={reasonId}
          value={reason}
          maxLength={MODERATION_REASON_MAX}
          rows={2}
          disabled={busy}
          onChange={(event) => setReason(event.target.value)}
          className="w-full rounded-sm border border-control-border bg-background px-3 py-2 text-text-primary focus-visible:border-accent focus-visible:outline-none"
        />
      </label>
      {problem ? <p role="alert" className={errorClass}>{problem}</p> : null}
      <div className="flex flex-wrap gap-2">
        {actions.map((action) => (
          <button
            key={action}
            type="button"
            disabled={busy}
            onClick={() => void run(action)}
            className={action === "HIDE" ? primaryButton : outlineButton}
          >
            {actionLabels[action]}
          </button>
        ))}
      </div>
    </div>
  );
}
