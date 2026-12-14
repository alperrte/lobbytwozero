"use client";

import { useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { Icon } from "@/shared/components/ui/icons";
import { SearchField } from "@/shared/components/ui/search-field";
import { useSocialMutations } from "../hooks/use-social-mutations";
import { socialErrorKey, type SocialErrorKey } from "../services/social-errors";
import { searchPeople } from "../services/social-service";
import type { SocialPerson } from "../types/social.types";
import { useAnnounce, useClearAnnouncement } from "./social-announcer";
import { usePerson } from "./use-person";

/** user-service arama kuralı: 2-32 karakter. */
const MIN_QUERY = 2;
const MAX_QUERY = 32;

/** Kullanıcı adı ya da görünen adla oyuncu arayıp arkadaşlık isteği gönderme. */
export function AddByNameForm() {
  const t = useTranslations("Social");
  const announce = useAnnounce();
  const clearAnnouncement = useClearAnnouncement();
  const mutations = useSocialMutations();
  const describe = usePerson();
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<SocialPerson[] | null>(null);
  const [searching, setSearching] = useState(false);
  const [error, setError] = useState<SocialErrorKey | "queryTooShort" | null>(null);

  async function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    clearAnnouncement();
    const value = query.trim();
    if (value.length < MIN_QUERY) {
      setResults(null);
      setError("queryTooShort");
      return;
    }
    setError(null);
    setSearching(true);
    try {
      setResults(await searchPeople(value));
    } catch (failure) {
      setResults(null);
      setError(socialErrorKey(failure));
    } finally {
      setSearching(false);
    }
  }

  async function send(person: SocialPerson) {
    clearAnnouncement();
    setError(null);
    const outcome = await mutations.sendTo(person.profile.userId);
    if (outcome.ok) {
      announce(t("announce.sent"));
    } else {
      setError(outcome.error);
    }
  }

  return (
    <div>
      <h3 className="mb-2 text-sm font-medium text-text-primary">{t("addByName.title")}</h3>
      <form noValidate onSubmit={search} className="flex gap-2">
        <SearchField
          className="flex-1"
          label={t("addByName.label")}
          placeholder={t("addByName.placeholder")}
          value={query}
          maxLength={MAX_QUERY}
          onChange={(event) => {
            setQuery(event.target.value);
            setError(null);
          }}
        />
        <button type="submit" disabled={searching} aria-busy={searching || undefined} className={buttonClass("secondary", "md", "shrink-0")}>
          {t("addByName.submit")}
        </button>
      </form>
      {error ? (
        <p role="alert" className="mt-1.5 flex items-start gap-1.5 text-sm text-brand-text">
          <Icon name="info" className="mt-0.5 size-4 shrink-0" />
          {error === "queryTooShort" ? t("addByName.tooShort") : t(`errors.${error}`)}
        </p>
      ) : null}
      {results?.length === 0 ? <output className="mt-2 block text-sm text-text-secondary">{t("addByName.empty")}</output> : null}
      {results?.length ? (
        <ul aria-label={t("addByName.results")} className="mt-3 max-h-72 space-y-2 overflow-y-auto">
          {results.map((person) => {
            const { name, handle, avatarUrl } = describe(person.profile);
            return (
              <li key={person.profile.userId} className="flex items-center gap-3 rounded-panel border border-border bg-surface-elevated/50 p-2.5">
                <Avatar seed={person.profile.avatarSeed} imageUrl={avatarUrl} name={name} size="sm" />
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-semibold text-text-primary">{name}</p>
                  {handle ? <p className="truncate text-xs text-text-secondary">{handle}</p> : null}
                </div>
                <button
                  type="button"
                  onClick={() => send(person)}
                  disabled={mutations.busy}
                  aria-label={t("addByName.sendNamed", { name })}
                  className={buttonClass("primary", "sm", "h-8 shrink-0 px-2.5 text-xs")}
                >
                  <Icon name="userPlus" className="size-4" />
                  {t("addByName.send")}
                </button>
              </li>
            );
          })}
        </ul>
      ) : null}
    </div>
  );
}
