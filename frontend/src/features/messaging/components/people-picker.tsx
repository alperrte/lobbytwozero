"use client";

import { useState, type FormEvent, type ReactNode } from "react";
import { useTranslations } from "next-intl";
import { searchPeople } from "@/features/social";
import { Avatar } from "@/shared/components/ui/avatar";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { SearchField } from "@/shared/components/ui/search-field";
import { apiUrl } from "@/shared/lib/api/client";
import { useFriendIds } from "../hooks/use-friends";
import { usePeople, type PersonView } from "../hooks/use-people";

/** user-service arama kuralı: 2-32 karakter. */
const MIN_QUERY = 2;
const MAX_QUERY = 32;

type PeoplePickerProps = Readonly<{
  /** Satırın sağındaki düğme ya da durum. */
  action: (person: PersonView) => ReactNode;
  /** Arama sorunu yokken gösterilecek pencere hatası. */
  error?: string | null;
}>;

/**
 * Grup pencerelerinin ortak kişi listesi ("Arkadaş Ekle" akışı): arama boşken arkadaşlar listelenir, ad ya da kullanıcı
 * adıyla her oyuncu aranabilir.
 */
export function PeoplePicker({ action, error }: PeoplePickerProps) {
  const t = useTranslations("Messaging");
  const friends = useFriendIds(true);
  const person = usePeople(friends.ids);
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<PersonView[] | null>(null);
  const [searching, setSearching] = useState(false);
  const [issue, setIssue] = useState<"tooShort" | "searchFailed" | null>(null);

  async function search() {
    const value = query.trim();
    if (value.length < MIN_QUERY) {
      setResults(null);
      setIssue("tooShort");
      return;
    }
    setIssue(null);
    setSearching(true);
    try {
      const found = await searchPeople(value);
      setResults(
        found.map(({ profile }) => ({
          userId: profile.userId,
          name: profile.displayName ?? profile.username ?? "",
          handle: profile.username ? `@${profile.username}` : null,
          avatarUrl: profile.avatarPath ? apiUrl(profile.avatarPath as `/${string}`) : null,
          deleted: false
        }))
      );
    } catch {
      setResults(null);
      setIssue("searchFailed");
    } finally {
      setSearching(false);
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void search();
  }

  const rows = results ?? friends.ids.map(person);
  const emptyText = results ? t("group.noResults") : friends.error ? t("new.friendsFailed") : t("group.noCandidates");

  return (
    <>
      <form noValidate onSubmit={submit} className="flex gap-2">
        <SearchField
          className="flex-1"
          label={t("group.searchLabel")}
          placeholder={t("group.searchPlaceholder")}
          value={query}
          maxLength={MAX_QUERY}
          onChange={(event) => {
            setQuery(event.target.value);
            setIssue(null);
            if (!event.target.value.trim()) setResults(null);
          }}
        />
        <button type="submit" disabled={searching} aria-busy={searching || undefined} className={buttonClass("secondary", "md", "shrink-0")}>
          {t("group.search")}
        </button>
      </form>
      {issue ?? error ? (
        <p role="alert" className="text-sm text-brand-text">
          {issue ? t(`group.${issue}`) : error}
        </p>
      ) : null}
      {!results && friends.loading ? (
        <p role="status" className="py-6 text-center text-sm text-text-secondary">{t("states.loading")}</p>
      ) : rows.length === 0 ? (
        <p className="py-6 text-center text-sm text-text-secondary">{emptyText}</p>
      ) : (
        <ul aria-label={t("group.addList")} className="max-h-72 space-y-2 overflow-y-auto">
          {rows.map((row) => (
            <li key={row.userId} className="flex items-center gap-3 rounded-panel border border-border bg-surface-elevated/50 p-2.5">
              <Avatar seed={row.userId} imageUrl={row.avatarUrl} name={row.name} size="sm" />
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-semibold text-text-primary">{row.name}</p>
                {row.handle ? <p className="truncate text-xs text-text-secondary">{row.handle}</p> : null}
              </div>
              {action(row)}
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
