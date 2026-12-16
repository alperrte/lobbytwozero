"use client";

import { useId } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import type { Listing, Owner } from "../types/lfp.types";

export type ListingActionProps = {
  listing: Listing;
  owner: Owner;
  mine: boolean;
  contacting: boolean;
  contactError: string | null;
  onContact: (listing: Listing) => void;
  className?: string;
};

/** İlandaki eylem: kendi ilanında "Düzenle", başkasınınkinde "Mesaj Gönder" (hata nedeni altında). */
export function ListingAction({ listing, owner, mine, contacting, contactError, onContact, className }: Readonly<ListingActionProps>) {
  const t = useTranslations("Lfp.actions");
  const errorId = useId();
  if (mine) {
    return (
      <Link href={{ pathname: "/find-team/[listingId]/edit", params: { listingId: listing.id } }} className={buttonClass("secondary", "md", cn("relative z-10", className))}>
        <Icon name="pencil" className="size-4" />
        {t("edit")}
      </Link>
    );
  }
  return (
    <>
      <button
        type="button"
        onClick={() => onContact(listing)}
        disabled={contacting}
        aria-busy={contacting || undefined}
        aria-describedby={contactError ? errorId : undefined}
        aria-label={t("messageNamed", { name: owner.name })}
        className={buttonClass("primary", "md", cn("relative z-10", className))}
      >
        <Icon name="send" className="size-5" />
        {contacting ? t("opening") : t("message")}
      </button>
      {contactError ? (
        <p id={errorId} role="alert" className="text-xs text-brand-text">
          {contactError}
        </p>
      ) : null}
    </>
  );
}
