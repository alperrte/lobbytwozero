"use client";

import { useEffect, useId, useState } from "react";
import { useTranslations } from "next-intl";
import { cn } from "@/shared/utils/cn";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { ModalDialog } from "@/shared/components/ui/modal-dialog";
import { ovalControlClass } from "@/shared/components/ui/styles";
import { AddMembersDialog } from "./add-members-dialog";
import { PeoplePicker } from "./people-picker";
import { ProfileLink } from "./profile-link";
import { useMessaging } from "../hooks/use-messaging";
import { usePeople } from "../hooks/use-people";
import { MAX_GROUP_TITLE, validateGroupTitle } from "../schemas/message-body";
import { messagingErrorKey } from "../services/messaging-errors";
import type { Conversation, ConversationId, MemberRole, UserId } from "../types/messaging.types";

const MAX_GROUP_MEMBERS = 100;

/**
 * Grup kurma (MSG-02): başlık + üyeler (arkadaşlar ya da adla arama). Birebir sohbet listeden arkadaşa tıklanarak açılır. Engel varsa sunucu
 * `403` döner; neden ve yön söylenmez.
 */
export function NewGroupDialog({ onClose, onOpened }: Readonly<{ onClose: () => void; onOpened: (conversationId: ConversationId) => void }>) {
  const t = useTranslations("Messaging");
  const { createGroup } = useMessaging();
  const [title, setTitle] = useState("");
  const [selected, setSelected] = useState<UserId[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [titleIssue, setTitleIssue] = useState<string | null>(null);
  const [membersMissing, setMembersMissing] = useState(false);
  const titleId = useId();

  async function run(task: () => Promise<Conversation>) {
    setBusy(true);
    setError(null);
    try {
      const conversation = await task();
      onOpened(conversation.id);
    } catch (cause) {
      setError(t(`errors.${messagingErrorKey(cause)}`));
      setBusy(false);
    }
  }

  function submitGroup() {
    // İki alan birlikte denetlenir: kullanıcı eksikleri tek seferde görür.
    const issue = validateGroupTitle(title);
    setTitleIssue(issue ? t(`group.titleIssue.${issue}`, { max: MAX_GROUP_TITLE }) : null);
    setMembersMissing(selected.length === 0);
    if (issue || selected.length === 0) return;
    void run(() => createGroup(title.trim(), selected));
  }

  return (
    <ModalDialog title={t("new.title")} onClose={onClose} closeLabel={t("dialog.close")}>
      <div className="space-y-1.5">
          <label htmlFor={titleId} className="text-sm font-medium">
            {t("group.titleLabel")}
          </label>
          <input
            id={titleId}
            value={title}
            maxLength={MAX_GROUP_TITLE}
            aria-invalid={titleIssue ? true : undefined}
            required
            aria-describedby={titleIssue ? `${titleId}-issue` : undefined}
            onChange={(event) => {
              setTitle(event.target.value);
              setTitleIssue(null);
            }}
            className="h-10 w-full rounded-xl border border-transparent bg-surface-elevated px-3.5 text-sm hover:border-control-border focus-visible:border-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus aria-invalid:border-primary"
          />
          <div className="flex justify-between gap-3 text-xs">
            <p id={`${titleId}-issue`} role="alert" className="text-brand-text">
              {titleIssue}
            </p>
            <span className="shrink-0 text-text-secondary">{`${[...title].length}/${MAX_GROUP_TITLE}`}</span>
          </div>
      </div>

      <PeoplePicker
        action={(person) =>
          selected.includes(person.userId) ? (
            <button
              type="button"
              onClick={() => setSelected((current) => current.filter((id) => id !== person.userId))}
              aria-label={t("group.removeSelected", { name: person.name })}
              className={buttonClass("ghost", "sm", "h-8 shrink-0 px-2.5 text-xs text-success")}
            >
              <Icon name="check" className="size-4" />
              {t("group.added")}
            </button>
          ) : (
            <button
              type="button"
              onClick={() => {
                setSelected((current) => [...current, person.userId]);
                setMembersMissing(false);
              }}
              disabled={selected.length >= MAX_GROUP_MEMBERS - 1}
              aria-label={t("group.addNamed", { name: person.name })}
              className={buttonClass("primary", "sm", "h-8 shrink-0 px-2.5 text-xs")}
            >
              <Icon name="userPlus" className="size-4" />
              {t("group.addOne")}
            </button>
          )
        }
      />

      {membersMissing ? (
        <p role="alert" className="text-xs text-brand-text">
          {t("group.pickMembers")}
        </p>
      ) : null}

      {error ? (
        <p role="alert" className="text-sm text-brand-text">
          {error}
        </p>
      ) : null}

      <div className="flex items-center justify-between gap-3">
          <p className="text-xs text-text-secondary" aria-live="polite">
            {t("group.selected", { count: selected.length })}
          </p>
          <button type="button" disabled={busy} aria-busy={busy || undefined} onClick={submitGroup} className={buttonClass("primary")}>
            {busy ? t("group.creating") : t("group.create")}
          </button>
      </div>
    </ModalDialog>
  );
}

/**
 * Grup bilgisi (MSG-03..05): üyeler ve rolleri, üye ekleme (sahip/yönetici), çıkarma (sahip herkesi, yönetici yalnız üyeyi),
 * rol değiştirme (yalnız sahip) ve gruptan ayrılma. Yetki kararı sunucudadır; arayüz yalnız izinli düğmeleri gösterir.
 */
export function GroupMembers({ conversationId, onLeft }: Readonly<{ conversationId: ConversationId; onLeft: () => void }>) {
  const t = useTranslations("Messaging");
  const { api, state, conversationChanged, conversationLeft } = useMessaging();
  const [conversation, setConversation] = useState<Conversation | null>(null);
  const [loadError, setLoadError] = useState<unknown>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [adding, setAdding] = useState(false);
  const [confirmLeave, setConfirmLeave] = useState(false);
  const [newTitle, setNewTitle] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    api.getConversation(conversationId, controller.signal).then(setConversation, (cause: unknown) => {
      if (!controller.signal.aborted) setLoadError(cause);
    });
    return () => controller.abort();
  }, [api, conversationId]);

  const memberIds = conversation?.members.map((member) => member.userId) ?? [];
  const person = usePeople(memberIds);
  const myRole = conversation?.myRole ?? "MEMBER";

  async function mutate(key: string, task: () => Promise<Conversation | void>) {
    setBusy(key);
    setError(null);
    try {
      const result = await task();
      if (result) {
        setConversation(result);
        conversationChanged(result);
      } else {
        const fresh = await api.getConversation(conversationId);
        setConversation(fresh);
        conversationChanged(fresh);
      }
    } catch (cause) {
      setError(t(`errors.${messagingErrorKey(cause)}`));
    } finally {
      setBusy(null);
    }
  }

  async function leave() {
    setBusy("leave");
    try {
      await api.leave(conversationId);
      conversationLeft(conversationId);
      onLeft();
    } catch (cause) {
      setError(t(`errors.${messagingErrorKey(cause)}`));
      setBusy(null);
      setConfirmLeave(false);
    }
  }

  const canRemove = (role: MemberRole) => myRole === "OWNER" || (myRole === "ADMIN" && role === "MEMBER");

  function rename() {
    const title = newTitle?.trim() ?? "";
    const issue = validateGroupTitle(title);
    if (issue) {
      setError(t(`group.titleIssue.${issue}`, { max: MAX_GROUP_TITLE }));
      return;
    }
    void mutate("rename", async () => {
      const updated = await api.renameGroup(conversationId, title);
      setNewTitle(null);
      return updated;
    });
  }

  return (
    <>
      <div className="space-y-3">
        {conversation && myRole !== "MEMBER" ? (
          newTitle === null ? (
            <button type="button" onClick={() => setNewTitle(conversation.title ?? "")} className={buttonClass("ghost", "sm")}>
              {t("group.rename")}
            </button>
          ) : (
            <form
              onSubmit={(event) => {
                event.preventDefault();
                rename();
              }}
              className="flex flex-wrap items-center gap-2"
            >
              <input
                autoFocus
                aria-label={t("group.name")}
                maxLength={MAX_GROUP_TITLE}
                value={newTitle}
                onChange={(event) => setNewTitle(event.target.value)}
                className={cn(ovalControlClass, "h-9 min-w-40 flex-1 px-3 text-sm")}
              />
              <button type="submit" disabled={busy !== null || !newTitle.trim()} className={buttonClass("secondary", "sm")}>
                {t("group.save")}
              </button>
              <button type="button" onClick={() => setNewTitle(null)} className={buttonClass("ghost", "sm")}>
                {t("dialog.cancel")}
              </button>
            </form>
          )
        ) : null}
        <h3 className="text-sm font-semibold text-text-secondary">
          {conversation ? t("list.members", { count: conversation.members.length }) : t("group.info")}
        </h3>
        {loadError ? (
          <p role="alert" className="text-sm text-brand-text">{t(`errors.${messagingErrorKey(loadError)}`)}</p>
        ) : !conversation ? (
          <p role="status" className="text-sm text-text-secondary">{t("states.loading")}</p>
        ) : (
          <>
            <ul className="space-y-1">
              {conversation.members.map((member) => {
                const view = person(member.userId);
                const self = member.userId === state.meId;
                return (
                  <li key={member.userId} className="flex flex-wrap items-center gap-3 rounded-panel px-2 py-2 hover:bg-surface-elevated">
                    <Avatar seed={member.userId} imageUrl={view.avatarUrl} name={view.name} size="sm" />
                    <span className="min-w-36 flex-1">
                      <ProfileLink person={view} className="block truncate text-sm font-semibold">{self ? t("group.youMember", { name: view.name }) : view.name}</ProfileLink>
                      <span className="block text-xs text-text-secondary">{t(`group.role.${member.role}`)}</span>
                    </span>
                    {!self && myRole === "OWNER" && member.role !== "OWNER" ? (
                      <button
                        type="button"
                        disabled={busy !== null}
                        onClick={() =>
                          void mutate(`role-${member.userId}`, () =>
                            api.changeRole(conversationId, member.userId, member.role === "ADMIN" ? "MEMBER" : "ADMIN")
                          )
                        }
                        className={buttonClass("ghost", "sm")}
                      >
                        {member.role === "ADMIN" ? t("group.demote") : t("group.promote")}
                      </button>
                    ) : null}
                    {!self && member.role !== "OWNER" && canRemove(member.role) ? (
                      <button
                        type="button"
                        disabled={busy !== null}
                        onClick={() => void mutate(`remove-${member.userId}`, () => api.removeMember(conversationId, member.userId))}
                        aria-label={t("group.removeNamed", { name: view.name })}
                        className={buttonClass("ghost", "sm", "text-brand-text hover:text-brand-text")}
                      >
                        {t("group.remove")}
                      </button>
                    ) : null}
                  </li>
                );
              })}
            </ul>

            {myRole !== "MEMBER" ? (
              <button
                type="button"
                onClick={() => {
                  setError(null);
                  setAdding(true);
                }}
                className={buttonClass("secondary", "sm", "self-start")}
              >
                {t("group.add")}
              </button>
            ) : null}
            {adding ? (
              <AddMembersDialog
                memberIds={memberIds}
                full={memberIds.length >= MAX_GROUP_MEMBERS}
                busy={busy !== null}
                error={error}
                onAdd={(userId) => void mutate("add", () => api.addMembers(conversationId, [userId]))}
                onClose={() => {
                  setError(null);
                  setAdding(false);
                }}
              />
            ) : null}

            {error && !adding ? (
              <p role="alert" className="text-sm text-brand-text">
                {error}
              </p>
            ) : null}

            <div className="border-t border-border pt-4">
              <button type="button" onClick={() => setConfirmLeave(true)} className={buttonClass("secondary", "md", "w-full text-brand-text")}>
                {t("group.leave")}
              </button>
            </div>
          </>
        )}
      </div>
      {confirmLeave ? (
        <ConfirmDialog
          title={t("group.leaveTitle")}
          description={myRole === "OWNER" ? t("group.leaveOwnerBody") : t("group.leaveBody")}
          confirmLabel={t("group.leaveConfirm")}
          cancelLabel={t("dialog.cancel")}
          tone="danger"
          busy={busy === "leave"}
          onConfirm={() => void leave()}
          onCancel={() => setConfirmLeave(false)}
        />
      ) : null}
    </>
  );
}
