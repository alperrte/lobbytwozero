"use client";

import { useTranslations } from "next-intl";
import { ModalDialog } from "@/shared/components/ui/modal-dialog";
import { AddByCodeForm } from "./add-by-code-form";
import { AddByNameForm } from "./add-by-name-form";
import { InviteCodeCard } from "./invite-code-card";
import { SocialAnnouncerProvider } from "./social-announcer";

/** "Arkadaş Ekle" penceresi: adla arama, davet koduyla ekleme ve kendi davet kodun. */
export function AddFriendDialog({ onClose }: Readonly<{ onClose: () => void }>) {
  const t = useTranslations("Social");
  return (
    <ModalDialog title={t("hero.addFriend")} closeLabel={t("dialogs.close")} onClose={onClose}>
      {/* Sonuç bandı pencerenin içinde durur; dışarıda kalsa modal arka planının altında görünmezdi. */}
      <SocialAnnouncerProvider>
        <AddByNameForm />
        <div className="border-t border-border pt-4">
          <AddByCodeForm />
        </div>
        <InviteCodeCard />
      </SocialAnnouncerProvider>
    </ModalDialog>
  );
}
