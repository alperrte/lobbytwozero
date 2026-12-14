"use client";

import { useCallback, useState } from "react";
import { useTranslations } from "next-intl";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { Link } from "@/shared/lib/i18n/navigation";
import { useSocialMutations } from "../hooks/use-social-mutations";
import { useSocialResource } from "../hooks/use-social-resource";
import { getRelationship } from "../services/social-service";
import type { Relationship, SocialPerson } from "../types/social.types";
import { PersonActionDialog, type PersonAction } from "./person-action-dialog";
import { PersonActionsMenu } from "./person-actions-menu";
import { SocialAnnouncerProvider, useAnnounce } from "./social-announcer";
import { usePerson } from "./use-person";

export type ProfileSocialActionsProps = {
  userId: string;
  username: string | null;
  displayName: string | null;
  avatarUrl?: string;
};

/** Profil sayfası tam adres verir; sosyal bileşenler gateway'e göreli yol bekler. */
function toPath(url: string | undefined): string | null {
  if (!url) return null;
  const parsed = new URL(url, "http://localhost");
  return `${parsed.pathname}${parsed.search}`;
}

/**
 * Başkasının oyuncu profilindeki sosyal düğmeler: ilişkiye göre ana eylem (ekle, gönderildi, kabul/ret, mesaj, engeli kaldır)
 * ve ⋯ menüsü (arkadaşlıktan çıkar, engelle). İlişki okunamazsa hiçbir düğme çizilmez (yanlış eylem sunulmaz).
 */
export function ProfileSocialActions(props: Readonly<ProfileSocialActionsProps>) {
  return (
    <SocialAnnouncerProvider>
      <Actions {...props} />
    </SocialAnnouncerProvider>
  );
}

function Actions({ userId, username, displayName, avatarUrl }: Readonly<ProfileSocialActionsProps>) {
  const load = useCallback((signal: AbortSignal) => getRelationship(userId, signal), [userId]);
  const relationship = useSocialResource(load);
  const [action, setAction] = useState<PersonAction | null>(null);
  const describe = usePerson();
  const person: SocialPerson = {
    profile: { userId, username, displayName, avatarPath: toPath(avatarUrl), avatarSeed: userId }
  };
  const name = describe(person.profile).name;
  const current = relationship.data;

  if (!current || current.userId !== userId || current.status === "SELF") {
    return null;
  }
  return (
    <div className="ltz-rounded flex flex-wrap items-center gap-2">
      <PrimaryActions relationship={current} name={name} onUnblock={() => setAction({ kind: "unblock", person })} />
      {current.status === "BLOCKED" ? null : (
        <PersonActionsMenu
          userId={userId}
          name={name}
          disabled={relationship.refreshing}
          canRemove={current.status === "FRIEND"}
          showProfile={false}
          onSelect={(kind) => setAction({ kind, person })}
        />
      )}
      <PersonActionDialog action={action} onClose={() => setAction(null)} />
    </div>
  );
}

function PrimaryActions({ relationship, name, onUnblock }: Readonly<{ relationship: Relationship; name: string; onUnblock: () => void }>) {
  const t = useTranslations("Social");
  const announce = useAnnounce();
  const mutations = useSocialMutations();
  const { status, userId, requestId } = relationship;

  async function run(outcome: Promise<Awaited<ReturnType<typeof mutations.sendTo>>>, done: "sent" | "cancelled" | "accepted" | "rejected") {
    const result = await outcome;
    if (result.ok) {
      announce(t(`announce.${done}`, { name }));
    } else {
      announce(t(`errors.${result.error}`), "error");
    }
  }

  if (status === "FRIEND") {
    return (
      <Link href={{ pathname: "/messages", query: { to: userId } }} aria-label={t("card.messageNamed", { name })} className={buttonClass("primary")}>
        <Icon name="message" className="size-4" />
        {t("card.message")}
      </Link>
    );
  }
  if (status === "BLOCKED") {
    return (
      <button type="button" onClick={onUnblock} className={buttonClass("secondary")}>
        {t("blocked.unblock")}
      </button>
    );
  }
  if (status === "REQUEST_SENT" && requestId) {
    return (
      <>
        <span className="inline-flex items-center gap-1.5 text-sm font-semibold text-success">
          <Icon name="check" className="size-4" />
          {t("addByName.sent")}
        </span>
        <button type="button" disabled={mutations.busy} onClick={() => run(mutations.cancel(requestId), "cancelled")} className={buttonClass("secondary")}>
          {t("requests.cancel")}
        </button>
      </>
    );
  }
  if (status === "REQUEST_RECEIVED" && requestId) {
    return (
      <>
        <button type="button" disabled={mutations.busy} onClick={() => run(mutations.accept(requestId), "accepted")} className={buttonClass("primary")}>
          {t("requests.accept")}
        </button>
        <button type="button" disabled={mutations.busy} onClick={() => run(mutations.reject(requestId), "rejected")} className={buttonClass("secondary")}>
          {t("requests.reject")}
        </button>
      </>
    );
  }
  return (
    <button type="button" disabled={mutations.busy} onClick={() => run(mutations.sendTo(userId), "sent")} className={buttonClass("primary")}>
      <Icon name="userPlus" className="size-4" />
      {t("hero.addFriend")}
    </button>
  );
}
