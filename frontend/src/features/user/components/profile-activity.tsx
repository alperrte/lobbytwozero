"use client";

import { useCallback, useState, type ReactNode } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { HTTP_STATUS } from "@/shared/constants/http-status";
import { ApiHttpError } from "@/shared/lib/api/client";
import { Link } from "@/shared/lib/i18n/navigation";
import { cn } from "@/shared/utils/cn";
import { useRemote, type Remote } from "../hooks/use-remote";
import {
  deleteMyNews,
  deleteMyPost,
  deleteMyReview,
  getMyHardwareReviews,
  getMyListings,
  getMyNews,
  getMyParticipations,
  getMyReviews,
  getRecentPosts
} from "../services/activity-api";
import type {
  ActivityPage,
  MyHardwareReview,
  MyListing,
  MyNews,
  MyParticipation,
  MyReview,
  RecentPost
} from "../types/activity.types";
import { ProfileSection, RemoteBody, sectionLinkClass } from "./remote-section";

/** Aktivite sekmesindeki içerik türleri; sekmedeki sırayla aynıdır. */
export const activityKinds = ["posts", "news", "reviews", "hardwareReviews", "listings", "events"] as const;
/** Aktivite türü anahtarı. */
export type ActivityKind = (typeof activityKinds)[number];

/** Satırda gösterilen durum rozetleri (gizli, taslak, kaldırıldı …). */
type Badge = "hidden" | "repost" | "draft" | "removed" | "archived" | "closed" | "expired" | "cancelled";

/** Her türün tamamının yönetildiği sayfa (düzenleme, silme, filtreler sahibinin özelliğindedir). */
const allHrefs = {
  posts: { pathname: "/profile", query: { tab: "posts" } },
  news: { pathname: "/profile", query: { tab: "news" } },
  reviews: "/reviews/mine",
  hardwareReviews: "/hardware",
  listings: "/find-team/mine",
  events: "/events/mine"
} as const;

/** Liste boşken önerilen ilk adım. */
const startHrefs = {
  posts: "/community/new",
  news: "/community/news/new",
  reviews: "/reviews",
  hardwareReviews: "/hardware",
  listings: "/find-team/new",
  events: "/events"
} as const;

/** Satır önizlemesinin en fazla karakter sayısı. */
const PREVIEW_CHARS = 220;

/** Metni tek satıra indirip önizleme uzunluğunda keser. `Array.from` emoji gibi çok baytlı karakterleri bölmez. */
function excerpt(value: string): string {
  const chars = Array.from(value.trim().replace(/\s+/g, " "));
  return chars.length > PREVIEW_CHARS ? `${chars.slice(0, PREVIEW_CHARS).join("")}…` : chars.join("");
}

const headingLinkClass = "hover:underline";
const actionClass =
  "inline-flex min-h-9 cursor-pointer items-center justify-center rounded-full border border-border px-3 text-xs font-semibold transition-colors duration-150 hover:border-primary disabled:cursor-not-allowed disabled:opacity-60";

/**
 * Aktivite sekmesi (yalnız kendi profilin): Community gönderileri, Content haberleri, Review incelemeleri, Hardware yorumları,
 * LFP ilanları ve Event katılımları. Her tür ayrı yüklenir; bir servisin hatası diğerlerini bozmaz. Her türden en yeni
 * beş kayıt gösterilir, tamamı sahibinin yönetim sayfasındadır. Gönderi, haber ve inceleme buradan
 * düzenlenmek üzere sahibinin düzenleyicisine açılır ya da onayla silinir. Metinler düz yazı olarak gösterilir.
 */
export function ProfileActivity({ userId }: { userId: string }) {
  const t = useTranslations("Profile.activity");
  const [kind, setKind] = useState<ActivityKind>("posts");

  return (
    <ProfileSection
      title={t("title")}
      action={
        <Link href={allHrefs[kind]} className={sectionLinkClass}>
          {t(`all.${kind}`)}
        </Link>
      }
    >
      <div role="group" aria-label={t("kindsLabel")} className="-mx-1 flex gap-2 overflow-x-auto px-1 pb-1">
        {activityKinds.map((item) => {
          const selected = item === kind;
          return (
            <button
              key={item}
              type="button"
              aria-pressed={selected}
              onClick={() => setKind(item)}
              className={cn(
                "min-h-10 shrink-0 cursor-pointer rounded-full border px-4 text-sm font-semibold transition-colors duration-150",
                selected
                  ? "border-primary/50 bg-primary/15 text-text-primary"
                  : "border-border text-text-secondary hover:border-primary hover:text-text-primary"
              )}
            >
              {t(`kinds.${item}`)}
            </button>
          );
        })}
      </div>
      <div className="mt-4">
        <KindPanel key={kind} kind={kind} userId={userId} />
      </div>
    </ProfileSection>
  );
}

/** Seçili türün panelini seçer. */
function KindPanel({ kind, userId }: { kind: ActivityKind; userId: string }) {
  switch (kind) {
    case "posts":
      return <PostsPanel userId={userId} />;
    case "news":
      return <NewsPanel />;
    case "reviews":
      return <ReviewsPanel />;
    case "hardwareReviews":
      return <HardwareReviewsPanel />;
    case "listings":
      return <ListingsPanel />;
    case "events":
      return <EventsPanel />;
  }
}

/** Community'deki son gönderiler. */
function PostsPanel({ userId }: { userId: string }) {
  const t = useTranslations("Profile.activity");
  const load = useCallback(
    async (signal: AbortSignal): Promise<ActivityPage<RecentPost>> => ({
      items: await getRecentPosts(userId, signal),
      total: null
    }),
    [userId]
  );
  const remote = useRemote(`posts:${userId}`, load);
  return (
    <ActivityList
      kind="posts"
      remote={remote}
      deleteItem={(post) => deleteMyPost(post.id)}
      renderRow={(post, requestDelete) => {
        const heading = post.title ?? (post.body ? excerpt(post.body) : t("untitled"));
        const badges: Badge[] = [];
        if (post.isRepost) badges.push("repost");
        if (post.hidden) badges.push("hidden");
        return (
          <Row
            date={post.createdAt}
            badges={badges}
            heading={
              <Link href={{ pathname: "/community/posts/[postId]", params: { postId: post.id } }} className={headingLinkClass}>
                {heading}
              </Link>
            }
            detail={post.title && post.body ? excerpt(post.body) : null}
            meta={
              <>
                <span>{t("likes", { count: post.likeCount })}</span>
                <span>{t("comments", { count: post.commentCount })}</span>
              </>
            }
            actions={
              <>
                {post.isRepost ? null : (
                  <Link
                    href={{ pathname: "/community/posts/[postId]", params: { postId: post.id }, query: { edit: "1" } }}
                    className={actionClass}
                  >
                    {t("edit")}
                  </Link>
                )}
                <DeleteButton onClick={requestDelete} />
              </>
            }
          />
        );
      }}
    />
  );
}

/** Content'teki haberlerin; sahibi silebilir. */
function NewsPanel() {
  const t = useTranslations("Profile.activity");
  const remote = useRemote("news", getMyNews);
  return (
    <ActivityList
      kind="news"
      remote={remote}
      deleteItem={(news) => deleteMyNews(news.id)}
      renderRow={(news, requestDelete) => {
        const title = news.title ?? t("untitled");
        const removed = news.status === "REMOVED";
        return (
          <Row
            date={news.createdAt}
            badges={newsBadges(news)}
            heading={
              news.status === "PUBLISHED" ? (
                <Link href={{ pathname: "/community/news/[contentId]", params: { contentId: news.id } }} className={headingLinkClass}>
                  {title}
                </Link>
              ) : (
                title
              )
            }
            detail={news.summary ? excerpt(news.summary) : null}
            actions={
              removed ? null : (
                <>
                  <Link href={{ pathname: "/community/news/edit/[contentId]", params: { contentId: news.id } }} className={actionClass}>
                    {t("edit")}
                  </Link>
                  <DeleteButton onClick={requestDelete} />
                </>
              )
            }
          />
        );
      }}
    />
  );
}

/** Haber durumunun rozet karşılığı; yayındaki haber rozetsizdir. */
function newsBadges(news: MyNews): Badge[] {
  if (news.status === "DRAFT") return ["draft"];
  if (news.status === "REMOVED") return ["removed"];
  if (news.status === "ARCHIVED") return ["archived"];
  return [];
}

/** Oyun incelemelerin (Review); silme sürüm numarasıyla yapılır. */
function ReviewsPanel() {
  const t = useTranslations("Profile.activity");
  const remote = useRemote("reviews", getMyReviews);
  return (
    <ActivityList
      kind="reviews"
      remote={remote}
      deleteItem={(review) => deleteMyReview(review.id, review.version)}
      renderRow={(review: MyReview, requestDelete) => (
        <Row
          date={review.createdAt}
          badges={review.status === "HIDDEN" ? ["hidden"] : review.status === "ARCHIVED" ? ["archived"] : []}
          heading={
            <Link href={{ pathname: "/reviews/[reviewId]", params: { reviewId: review.id } }} className={headingLinkClass}>
              {review.body ? excerpt(review.body) : t("untitled")}
            </Link>
          }
          actions={
            // Moderasyondaki inceleme düzenlenemez; arşivlenmiş olan silinemez de (Review sözleşmesi).
            review.status === "ARCHIVED" ? null : (
              <>
                {review.status === "VISIBLE" ? (
                  <Link
                    href={{ pathname: "/reviews/games/[gameId]/write", params: { gameId: review.gameId } }}
                    className={actionClass}
                  >
                    {t("edit")}
                  </Link>
                ) : null}
                <DeleteButton onClick={requestDelete} />
              </>
            )
          }
        />
      )}
    />
  );
}

/** Donanım yorumların (Hardware); yalnız listelenir. */
function HardwareReviewsPanel() {
  const t = useTranslations("Profile.activity");
  const remote = useRemote("hardwareReviews", getMyHardwareReviews);
  return (
    <ActivityList
      kind="hardwareReviews"
      remote={remote}
      renderRow={(review: MyHardwareReview) => (
        <Row
          date={review.createdAt}
          badges={review.hidden ? ["hidden"] : []}
          heading={
            <Link href={{ pathname: "/hardware/[productId]", params: { productId: review.productId } }} className={headingLinkClass}>
              {review.body ? excerpt(review.body) : t("untitled")}
            </Link>
          }
          meta={review.rating !== null ? <span>{t("rating", { rating: review.rating })}</span> : null}
        />
      )}
    />
  );
}

/** Donanım ilanların (Hardware); yalnız listelenir. */
function ListingsPanel() {
  const t = useTranslations("Profile.activity");
  const remote = useRemote("listings", getMyListings);
  return (
    <ActivityList
      kind="listings"
      remote={remote}
      renderRow={(listing: MyListing) => (
        <Row
          date={listing.createdAt}
          badges={listing.status === "CLOSED" ? ["closed"] : listing.status === "EXPIRED" ? ["expired"] : []}
          heading={listing.gameTitle ?? t("untitled")}
          detail={listing.description ? excerpt(listing.description) : null}
          actions={
            listing.status === "OPEN" ? (
              <Link href={{ pathname: "/find-team/[listingId]/edit", params: { listingId: listing.id } }} className={actionClass}>
                {t("edit")}
              </Link>
            ) : null
          }
        />
      )}
    />
  );
}

/** Katıldığın etkinlikler (Event); yalnız listelenir. */
function EventsPanel() {
  const t = useTranslations("Profile.activity");
  const format = useFormatter();
  const remote = useRemote("events", getMyParticipations);
  return (
    <ActivityList
      kind="events"
      remote={remote}
      renderRow={(participation: MyParticipation) => (
        <Row
          date={null}
          badges={participation.cancelled ? ["cancelled"] : []}
          heading={
            <Link href={{ pathname: "/events/[eventId]", params: { eventId: participation.eventId } }} className={headingLinkClass}>
              {participation.title ?? t("untitled")}
            </Link>
          }
          meta={
            participation.startsAt ? (
              <span>
                {t("startsAt", {
                  date: format.dateTime(new Date(participation.startsAt), { dateStyle: "medium", timeStyle: "short" })
                })}
              </span>
            ) : null
          }
        />
      )}
    />
  );
}

/** Son silme denemesinin sonucu: başarılı, sunucu izin vermedi ya da hata; `null` = henüz deneme yok. */
type DeleteOutcome = "done" | "blocked" | "failed" | null;

/**
 * Bir türün listesi: yükleniyor/hata/boş/dolu durumları, toplam sayı (biliniyorsa) ve isteğe bağlı silme akışı. Silme önce onay
 * ister; başarıda liste yeniden yüklenir. Moderasyon ya da sürüm çakışması (403/409) ayrı bir mesajla bildirilir.
 */
function ActivityList<T extends { id: string }>({
  kind,
  remote,
  renderRow,
  deleteItem
}: {
  kind: ActivityKind;
  remote: Remote<ActivityPage<T>>;
  renderRow: (item: T, requestDelete: () => void) => ReactNode;
  deleteItem?: (item: T) => Promise<void>;
}) {
  const t = useTranslations("Profile.activity");
  const [target, setTarget] = useState<T | null>(null);
  const [busy, setBusy] = useState(false);
  const [outcome, setOutcome] = useState<DeleteOutcome>(null);

  async function confirmDelete() {
    if (!target || !deleteItem) return;
    setBusy(true);
    try {
      await deleteItem(target);
      setOutcome("done");
      remote.retry();
    } catch (error) {
      const blocked =
        error instanceof ApiHttpError &&
        (error.status === HTTP_STATUS.FORBIDDEN || error.status === HTTP_STATUS.CONFLICT || error.status === HTTP_STATUS.NOT_FOUND);
      setOutcome(blocked ? "blocked" : "failed");
    } finally {
      setBusy(false);
      setTarget(null);
    }
  }

  return (
    <>
      {outcome === "done" ? (
        <p role="status" className="mb-3 text-sm text-text-secondary">
          {t("deleted")}
        </p>
      ) : outcome ? (
        <p role="alert" className="mb-3 text-sm text-brand-text">
          {t(outcome === "blocked" ? "deleteBlocked" : "deleteFailed")}
        </p>
      ) : null}
      <RemoteBody remote={remote}>
        {(page) =>
          page.items.length === 0 ? (
            <div className="flex flex-wrap items-center gap-3">
              <p className="text-sm text-text-secondary">{t(`empty.${kind}`)}</p>
              <Link href={startHrefs[kind]} className={sectionLinkClass}>
                {t(`start.${kind}`)}
              </Link>
            </div>
          ) : (
            <div className="flex flex-col gap-3">
              {page.total !== null ? (
                <p className="text-xs text-text-secondary">{t("total", { count: page.total })}</p>
              ) : null}
              <ul className="flex flex-col gap-3">
                {page.items.map((item) => (
                  <li key={item.id}>
                    {renderRow(item, () => {
                      setOutcome(null);
                      setTarget(item);
                    })}
                  </li>
                ))}
              </ul>
            </div>
          )
        }
      </RemoteBody>
      {target && deleteItem ? (
        <ConfirmDialog
          tone="danger"
          title={t("confirmDelete.title")}
          description={t("confirmDelete.body")}
          confirmLabel={busy ? t("confirmDelete.busy") : t("confirmDelete.confirm")}
          cancelLabel={t("confirmDelete.cancel")}
          busy={busy}
          onConfirm={() => void confirmDelete()}
          onCancel={() => setTarget(null)}
        />
      ) : null}
    </>
  );
}

/** Satırdaki "Sil" düğmesi; yalnız onay penceresini açar. */
function DeleteButton({ onClick }: { onClick: () => void }) {
  const t = useTranslations("Profile.activity");
  return (
    <button type="button" onClick={onClick} className={cn(actionClass, "hover:text-brand-text")}>
      {t("delete")}
    </button>
  );
}

/** Ortak satır görünümü: tarih ve rozetler, başlık, kısa metin, ek bilgi ve işlemler. */
function Row({
  date,
  badges,
  heading,
  detail = null,
  meta = null,
  actions = null
}: {
  date: string | null;
  badges: readonly Badge[];
  heading: ReactNode;
  detail?: string | null;
  meta?: ReactNode;
  actions?: ReactNode;
}) {
  const t = useTranslations("Profile.activity");
  const format = useFormatter();
  return (
    <article className="rounded-panel border border-border bg-surface-elevated p-4">
      {date || badges.length > 0 ? (
        <div className="flex flex-wrap items-center gap-2 text-xs text-text-secondary">
          {date ? <time dateTime={date}>{format.dateTime(new Date(date), { dateStyle: "medium" })}</time> : null}
          {badges.map((badge) => (
            <span key={badge} className="rounded-full border border-border px-2 py-0.5">
              {t(`badges.${badge}`)}
            </span>
          ))}
        </div>
      ) : null}
      <h3 className="mt-2 text-sm font-semibold break-words text-text-primary first:mt-0">{heading}</h3>
      {detail ? <p className="mt-1 text-sm break-words text-text-secondary">{detail}</p> : null}
      {meta || actions ? (
        <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
          <p className="flex flex-wrap gap-4 text-xs text-text-secondary">{meta}</p>
          {actions ? <div className="flex flex-wrap gap-2">{actions}</div> : null}
        </div>
      ) : null}
    </article>
  );
}
