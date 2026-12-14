"use client";

import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { ModalDialog } from "@/shared/components/ui/modal-dialog";
import type { UserId } from "../types/messaging.types";
import { PeoplePicker } from "./people-picker";

type AddMembersDialogProps = Readonly<{
  memberIds: readonly UserId[];
  /** Grup üst sınırına ulaşıldı. */
  full: boolean;
  busy: boolean;
  error: string | null;
  onAdd: (userId: UserId) => void;
  onClose: () => void;
}>;

/** Var olan gruba üye ekleme: her satır tek tıkla eklenir. Engel varsa sunucu reddeder. */
export function AddMembersDialog({ memberIds, full, busy, error, onAdd, onClose }: AddMembersDialogProps) {
  const t = useTranslations("Messaging");
  return (
    <ModalDialog title={t("group.add")} closeLabel={t("dialog.close")} onClose={onClose}>
      <PeoplePicker
        error={error}
        action={(person) =>
          memberIds.includes(person.userId) ? (
            <span className="inline-flex shrink-0 items-center gap-1 text-xs font-semibold text-success">
              <Icon name="check" className="size-4" />
              {t("group.inGroup")}
            </span>
          ) : (
            <button
              type="button"
              onClick={() => onAdd(person.userId)}
              disabled={busy || full}
              aria-label={t("group.addNamed", { name: person.name })}
              className={buttonClass("primary", "sm", "h-8 shrink-0 px-2.5 text-xs")}
            >
              <Icon name="userPlus" className="size-4" />
              {t("group.addOne")}
            </button>
          )
        }
      />
      {full ? <p className="text-xs text-text-secondary">{t("group.full")}</p> : null}
    </ModalDialog>
  );
}
