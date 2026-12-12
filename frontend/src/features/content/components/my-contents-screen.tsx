"use client";

import { useState } from "react";
import { useLocale, useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { buttonClass } from "@/shared/components/ui/button-styles";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { Icon } from "@/shared/components/ui/icons";
import { Select } from "@/shared/components/ui/select";
import { Link, useRouter } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useAction } from "../hooks/use-action";
import { usePagedList } from "../hooks/use-paged-list";
import { useViewer, type Viewer } from "../hooks/use-viewer";
import { deleteContent, featureContent, fetchManaged, publishContent, unfeatureContent, type ManagedQuery } from "../services/content-api";
import { CONTENT_TYPES, type ContentLocale, type ContentStatus, type ContentType, type ManagedCard } from "../types/content.types";
import { permissionsFor } from "./content-detail-screen";
import { ContentHeading, ContentTabs, CreateActions } from "./content-frame";
import {
  ActionError,
  CampaignBadge,
  Chip,
  Cover,
  DateText,
  EmptyState,
  ErrorState,
  LoadMore,
  LoadingCards,
  SignInRequired,
  StatusBadge,
  TypeBadge,
  panel,
  useImageAlt
} from "./content-ui";

type View = "mine" | "drafts";
const STATUSES: readonly ContentStatus[] = ["DRAFT", "PUBLISHED", "REMOVED"];

function useManagedQuery(view: View, viewer: Viewer) {
  const params = useSearchParams();
  const locale = useLocale() as ContentLocale;
  const scope: ManagedQuery["scope"] = viewer.isAdmin && params.get("scope") === "OFFICIAL" ? "OFFICIAL" : "OWN";
  const rawStatus = params.get("status");
  const status: ContentStatus | "" = view === "drafts" ? "DRAFT" : STATUSES.includes(rawStatus as ContentStatus) ? (rawStatus as ContentStatus) : "";
  const rawType = params.get("type");
  const type: ContentType | "" = scope === "OFFICIAL" ? "" : CONTENT_TYPES.includes(rawType as ContentType) ? (rawType as ContentType) : "";
  return { scope, status, type, locale } satisfies ManagedQuery;
}

/**
 * İçeriklerim ve Taslaklarım (CONT-13/14): `GET /me/contents`. Oturum ister; yönetici "Resmî duyurular" kapsamına geçebilir
 * (bütün yöneticilerin duyuruları). Satır eylemleri yetkiye göre görünür ve sunucu yanıtıyla listeyi günceller.
 */
export function MyContentsScreen({ view }: { view: View }) {
  const t = useTranslations("Content.mine");
  const viewer = useViewer();
  const router = useRouter();
  const query = useManagedQuery(view, viewer);
  const signedIn = viewer.status === "authenticated";
  const key = signedIn ? `managed:${viewer.accountId}:${query.scope}:${query.status}:${query.type}:${query.locale}` : null;
  const list = usePagedList<ManagedCard>(key, (cursor, signal) => fetchManaged(query, cursor, signal));
  const pathname = view === "drafts" ? "/news/drafts" : "/news/mine";
  const filtered = query.status !== "" && view === "mine" ? true : query.type !== "";

  function setQuery(next: Partial<Pick<ManagedQuery, "scope" | "status" | "type">>) {
    const merged = { scope: query.scope, status: query.status, type: query.type, ...next };
    const search: Record<string, string> = {};
    if (merged.scope === "OFFICIAL") search.scope = "OFFICIAL";
    if (view === "mine" && merged.status) search.status = merged.status;
    if (merged.scope !== "OFFICIAL" && merged.type) search.type = merged.type;
    router.replace({ pathname, query: search }, { scroll: false });
  }

  const title = view === "drafts" ? t("draftsTitle") : t("title");
  const description = view === "drafts" ? t("draftsDescription") : t("description");

  if (viewer.status === "loading") {
    return (
      <div>
        <ContentHeading title={title} description={description} />
        <LoadingCards count={3} layout="rows" />
      </div>
    );
  }
  if (!signedIn) {
    return (
      <div>
        <ContentHeading title={title} description={description} />
        <ContentTabs />
        <SignInRequired title={t("signInTitle")} description={t("signInDescription")} />
      </div>
    );
  }

  const tStatus = (status: ContentStatus) => t(`status.${status}`);
  const tType = (type: ContentType) => t(`type.${type}`);

  return (
    <div>
      <ContentHeading title={title} description={description} actions={<CreateActions compact />} />
      <ContentTabs />

      <div className="mb-5 flex flex-wrap items-center gap-3" role="group" aria-label={t("filters")}>
        {viewer.isAdmin ? (
          <div role="group" aria-label={t("scope.label")} className="inline-flex rounded-control border border-border p-0.5">
            {(["OWN", "OFFICIAL"] as const).map((scope) => (
              <button
                key={scope}
                type="button"
                aria-pressed={query.scope === scope}
                onClick={() => setQuery({ scope, type: "" })}
                className={cn(
                  "inline-flex min-h-9 items-center gap-1.5 rounded-control px-3 text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus",
                  query.scope === scope ? "bg-primary text-primary-foreground" : "text-text-secondary hover:text-text-primary"
                )}
              >
                <Icon name={scope === "OWN" ? "user" : "shield"} className="size-4" />
                {t(`scope.${scope}`)}
              </button>
            ))}
          </div>
        ) : null}
        {view === "mine" ? (
          <div className="min-w-40">
            <Select
              aria-label={t("statusFilter")}
              value={query.status}
              onChange={(value) => setQuery({ status: value as ContentStatus | "" })}
              options={[{ value: "", label: t("allStatuses") }, ...STATUSES.map((status) => ({ value: status, label: tStatus(status) }))]}
            />
          </div>
        ) : null}
        {query.scope === "OWN" ? (
          <div className="min-w-40">
            <Select
              aria-label={t("typeFilter")}
              value={query.type}
              onChange={(value) => setQuery({ type: value as ContentType | "" })}
              options={[
                { value: "", label: t("allTypes") },
                ...CONTENT_TYPES.filter((type) => type !== "ANNOUNCEMENT" || viewer.isAdmin).map((type) => ({ value: type, label: tType(type) }))
              ]}
            />
          </div>
        ) : null}
      </div>

      <section aria-label={title} aria-busy={list.loading}>
        {list.loading ? (
          <LoadingCards count={3} layout="rows" />
        ) : list.error ? (
          <ErrorState error={list.error} retry={list.reload} />
        ) : list.items.length === 0 ? (
          filtered ? (
            <EmptyState icon="search" title={t("noResults")} />
          ) : (
            <EmptyState icon={view === "drafts" ? "pencil" : "fileText"} title={view === "drafts" ? t("draftsEmpty") : t("empty")} description={t("emptyDescription")}>
              <CreateActions />
            </EmptyState>
          )
        ) : (
          <ul className="space-y-3">
            {list.items.map((item) => (
              <li key={item.id}>
                <ManagedRow
                  item={item}
                  viewer={viewer}
                  onUpdated={(next) => list.update(item.id, () => next)}
                  onRemoved={() => list.remove(item.id)}
                  hideOnPublish={view === "drafts"}
                />
              </li>
            ))}
          </ul>
        )}
        <LoadMore hasMore={list.hasMore} loading={list.loadingMore} error={list.moreError} onMore={list.loadMore} />
      </section>
    </div>
  );
}

function ManagedRow({
  item,
  viewer,
  onUpdated,
  onRemoved,
  hideOnPublish
}: {
  item: ManagedCard;
  viewer: Viewer;
  onUpdated: (item: ManagedCard) => void;
  onRemoved: () => void;
  hideOnPublish: boolean;
}) {
  const t = useTranslations("Content.manage");
  const tMine = useTranslations("Content.mine");
  const alt = useImageAlt();
  const can = permissionsFor(item, viewer);
  const [confirming, setConfirming] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const publish = useAction(publishContent);
  const feature = useAction((id: string, on: boolean) => (on ? featureContent(id) : unfeatureContent(id)));
  const remove = useAction(deleteContent);
  const busy = publish.pending || feature.pending || remove.pending;

  async function onPublish() {
    setNotice(null);
    const result = await publish.run(item.id);
    if (!result.ok) return;
    if (hideOnPublish) onRemoved();
    else {
      onUpdated({ ...item, status: result.value.status, publishedAt: result.value.publishedAt, updatedAt: result.value.updatedAt });
      setNotice(t("published"));
    }
  }

  async function onFeature() {
    setNotice(null);
    const result = await feature.run(item.id, !item.featured);
    if (result.ok) {
      onUpdated({ ...item, featured: result.value.featured });
      setNotice(result.value.featured ? t("featuredOn") : t("featuredOff"));
    }
  }

  async function onDelete() {
    const result = await remove.run(item.id);
    if (result.ok) {
      setConfirming(false);
      onRemoved();
    }
  }

  return (
    <article className={cn(panel, "flex flex-col gap-4 p-4 sm:flex-row")} aria-labelledby={`managed-${item.id}`}>
      <Cover src={item.coverSrc} alt={alt(null, item.title, item.coverAlt)} className="aspect-video w-full shrink-0 rounded-panel sm:aspect-square sm:w-24 sm:self-start" />
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          <StatusBadge status={item.status} />
          <TypeBadge type={item.type} />
          {item.featured ? (
            <Chip tone="brand">
              <Icon name="star" className="size-3.5" />
              {tMine("featured")}
            </Chip>
          ) : null}
          {item.campaign ? <CampaignBadge campaign={item.campaign} /> : null}
        </div>
        <h2 id={`managed-${item.id}`} className="mt-2 line-clamp-2 font-display text-lg font-semibold leading-snug text-text-primary">
          <Link href={{ pathname: "/news/[contentId]", params: { contentId: item.id } }} className="hover:text-brand-text focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus">
            {item.title}
          </Link>
        </h2>
        <p className="mt-1 text-xs text-text-secondary">
          {item.status === "PUBLISHED" && item.publishedAt ? (
            <>
              {tMine("publishedAt")} <DateText value={item.publishedAt} />
            </>
          ) : (
            <>
              {tMine("updatedAt")} <DateText value={item.updatedAt} />
            </>
          )}
        </p>
        {item.status === "REMOVED" ? (
          <p className="mt-2 rounded-control border border-warning/50 bg-warning/10 px-3 py-2 text-sm text-text-primary">
            <span className="font-semibold">{tMine("removalReason")}</span> {item.removalReason?.trim() || tMine("noReason")}
          </p>
        ) : null}
        <ActionError error={publish.error} operation="publish" className="mt-3" />
        <ActionError error={feature.error} operation="feature" className="mt-3" />
        {notice ? (
          <p role="status" className="mt-2 text-sm font-semibold text-success">
            {notice}
          </p>
        ) : null}
      </div>
      <div className="flex shrink-0 flex-wrap gap-2 *:flex-1 sm:w-44 sm:flex-col sm:*:flex-none">
        {can.publish ? (
          <button type="button" className={buttonClass("primary", "sm")} onClick={onPublish} disabled={busy} aria-busy={publish.pending}>
            <Icon name="send" className="size-4" />
            {publish.pending ? t("publishing") : t("publish")}
          </button>
        ) : null}
        {can.edit ? (
          <Link href={{ pathname: "/news/edit/[contentId]", params: { contentId: item.id } }} className={buttonClass("secondary", "sm")}>
            <Icon name="pencil" className="size-4" />
            {t("edit")}
            <span className="sr-only">: {item.title}</span>
          </Link>
        ) : null}
        {can.feature ? (
          <button type="button" className={buttonClass("secondary", "sm")} onClick={onFeature} disabled={busy} aria-pressed={item.featured} aria-busy={feature.pending}>
            <Icon name="star" className="size-4" />
            {item.featured ? t("unfeature") : t("feature")}
          </button>
        ) : null}
        {can.remove ? (
          <button type="button" className={buttonClass("secondary", "sm", "text-brand-text! hover:border-primary")} onClick={() => setConfirming(true)} disabled={busy}>
            <Icon name="trash" className="size-4" />
            {t("delete")}
            <span className="sr-only">: {item.title}</span>
          </button>
        ) : null}
      </div>
      {confirming ? (
        <ConfirmDialog
          title={t("deleteTitle")}
          description={t("deleteDescription")}
          confirmLabel={remove.pending ? t("deleting") : t("deleteConfirm")}
          cancelLabel={t("cancel")}
          tone="danger"
          busy={remove.pending}
          onConfirm={onDelete}
          onCancel={() => {
            remove.clearError();
            setConfirming(false);
          }}
        >
          <ActionError error={remove.error} operation="delete" className="mt-3" />
        </ConfirmDialog>
      ) : null}
    </article>
  );
}
