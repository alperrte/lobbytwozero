"use client";

import Image from "next/image";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { useLocale, useTranslations } from "next-intl";
import { AuthorLine } from "@/features/community/components/post-parts";
import { useAuthors } from "@/features/community/hooks/use-directory";
import { splitEasterEggBody } from "@/features/community/services/easter-egg-source";
import { Link } from "@/shared/lib/i18n/navigation";
import { ModalDialog } from "@/shared/components/ui/modal-dialog";
import { hasSessionHint } from "@/shared/lib/session/session-hint";
import { ApiHttpError, apiUrl } from "@/shared/lib/api/client";
import { GameExperiences } from "@/features/performance";
import { useGameResource } from "../hooks/use-game-resource";
import { moduleTypes, type Achievement, type CommunityDetail, type ModulePage, type ModuleType } from "../types/game";
import { isGameId, publishEasterEgg } from "../services/game-api";
import { controlClass, GameStatus } from "./game-status";
import { ovalChoiceClass, Pagination } from "./game-ui";

function EasterEggImage({ path }: { path: `/api/v1/community/${string}` }) {
  const t = useTranslations("Game.easterEgg");
  const [failed, setFailed] = useState(false);
  if (failed) return <p className="text-sm text-text-secondary">{t("imageUnavailable")}</p>;
  return <Image unoptimized src={apiUrl(path)} alt={t("image")} width={640} height={360} loading="lazy"
    onError={() => setFailed(true)} className="h-auto max-w-full rounded" />;
}

function ContentDetail({ gameId, contentId, type, onBack }: { gameId: string; contentId: string; type: ModuleType; onBack: () => void }) {
  const t = useTranslations("Game");
  const locale = useLocale();
  const easterEgg = type === "EASTER_EGGS";
  const result = useGameResource<CommunityDetail>({ kind: "content", gameId, contentId, ...(easterEgg ? { type } : {}) });
  const body = result.data?.body ?? "";
  const { description, source } = splitEasterEggBody(body);
  const author = useAuthors([easterEgg ? result.data?.authorId : null], easterEgg && hasSessionHint());
  return <div className="space-y-5">
    <button type="button" className={controlClass} onClick={onBack}>{t("backToContent")}</button>
    <GameStatus {...result} onRetry={result.reload} />
    {result.data && <article className="max-w-prose space-y-5 break-words">
      <h3 className="font-display text-2xl font-semibold">{result.data.title}</h3>
      {easterEgg ? <AuthorLine authorId={result.data.authorId} lookups={{ author, game: () => null }}
        createdAt={result.data.publishedAt} /> :
        <p className="text-sm text-text-secondary"><time dateTime={result.data.publishedAt}>{new Date(result.data.publishedAt).toLocaleDateString(locale)}</time></p>}
      <p className="whitespace-pre-wrap leading-relaxed">{description}</p>
      {easterEgg && result.data.images?.map(image => {
        const path = `/api/v1/community/posts/${contentId}/images/${image.id}` as const;
        return isGameId(image.id) && image.contentUrl === path ? <EasterEggImage key={image.id} path={path} /> : null;
      })}
      {source && <a className="text-brand-text underline" href={source} target="_blank" rel="noopener noreferrer">{t("easterEgg.source")}</a>}
      <Link href={{ pathname: "/community/posts/[postId]", params: { postId: contentId } }}
        className="text-brand-text underline">{t("easterEgg.communityDetail")}</Link>
      <p className="text-sm text-text-secondary">{t("interactions", { likes: result.data.likeCount, comments: result.data.commentCount })}</p>
    </article>}
  </div>;
}

function AchievementItem({ item }: { item: Achievement }) {
  const t = useTranslations("Game");
  const locale = useLocale();
  const [failedIcon, setFailedIcon] = useState<string>();
  const icon = item.hidden ? item.lockedIconUrl : item.iconUrl;
  const percent = item.globalPercent;
  const turkish = locale === "tr";
  const title = turkish ? item.titleTr ?? item.title : item.title;
  const description = turkish ? item.descriptionTr ?? item.description : item.description;
  return <li className="flex items-start gap-4 py-5">
    <div className="size-12 shrink-0 rounded bg-surface-elevated" aria-hidden="true">
      {icon && icon !== failedIcon && <Image unoptimized src={icon} alt="" width={48} height={48}
        loading="lazy" referrerPolicy="no-referrer" onError={() => setFailedIcon(icon)} className="rounded" />}
    </div>
    <div className="min-w-0 break-words">
      <h3 className="font-display text-lg font-semibold">{title}</h3>
      {item.hidden ? <p className="text-sm text-text-secondary">{t("hiddenAchievement")}</p> :
        description && <p className="mt-2 whitespace-pre-wrap text-text-secondary">{description}</p>}
      {typeof percent === "number" && <p className="text-sm text-text-secondary">
        {t("globalAchievementPercent", { percent: new Intl.NumberFormat(locale, { style: "percent", maximumFractionDigits: 2 }).format(percent / 100) })}
      </p>}
    </div>
  </li>;
}

function EasterEggForm({ gameId, onPublished }: { gameId: string; onPublished: () => void }) {
  const t = useTranslations("Game.easterEgg");
  const [open, setOpen] = useState(false);
  const [pending, setPending] = useState(false);
  const [outcome, setOutcome] = useState<"published" | "error" | "unauthorized">();
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending) return;
    const form = event.currentTarget;
    const fields = new FormData(form);
    setPending(true);
    setOutcome(undefined);
    try {
      await publishEasterEgg(gameId, String(fields.get("title")), String(fields.get("description")), String(fields.get("source")));
      setOutcome("published");
      setOpen(false);
      onPublished();
    } catch (error) {
      setOutcome(error instanceof ApiHttpError && [401, 403].includes(error.status) ? "unauthorized" : "error");
    } finally {
      setPending(false);
    }
  }
  return <div className="mb-4 space-y-3">
    <button type="button" aria-haspopup="dialog" className={controlClass} onClick={() => { setOutcome(undefined); setOpen(true); }}>{t("add")}</button>
    {outcome === "published" && <p role="status" className="text-sm text-success">{t(outcome)}</p>}
    {open && <ModalDialog title={t("add")} description={t("manual")} closeLabel={t("close")} dismissible={!pending} onClose={() => setOpen(false)}>
      <form onSubmit={submit} className="grid gap-4">
        <label className="grid gap-1">{t("title")}<input name="title" required maxLength={120} className={controlClass} /></label>
        <label className="grid gap-1">{t("description")}<textarea name="description" required maxLength={4450} rows={4} className={controlClass} /></label>
        <label className="grid gap-1">{t("source")}<input name="source" type="url" required maxLength={500} className={controlClass} /></label>
        {outcome && outcome !== "published" && <p role="alert" className="text-sm text-brand-text">{t(outcome)}</p>}
        <button className={`${controlClass} justify-self-end`} type="submit" disabled={pending}>{t(pending ? "publishing" : "publish")}</button>
      </form>
    </ModalDialog>}
  </div>;
}

function ModuleContent({ gameId, type }: { gameId: string; type: ModuleType }) {
  const t = useTranslations("Game");
  const [page, setPage] = useState(0);
  const [contentId, setContentId] = useState<string>();
  const result = useGameResource<ModulePage>({ kind: "module", gameId, type, page });
  const sync = result.data?.kind === "achievements" ? result.data.syncState : undefined;
  const pollCount = useRef(0);
  const { reload, loading } = result;
  useEffect(() => {
    if (loading || (sync !== "PENDING" && sync !== "SYNCING") || pollCount.current >= 8) return;
    const timer = setTimeout(() => {
      if (document.visibilityState === "visible") {
        pollCount.current++;
        reload();
      }
    }, 5000);
    return () => clearTimeout(timer);
  }, [loading, sync, reload]);
  const notice = sync && sync !== "AVAILABLE" ? t(`achievementSync.${sync}`) : undefined;
  if (contentId) return <ContentDetail gameId={gameId} contentId={contentId} type={type} onBack={() => { setContentId(undefined); result.reload(); }} />;
  return <div>
    {type === "EASTER_EGGS" && <EasterEggForm gameId={gameId}
      onPublished={() => { if (page === 0) result.reload(); else setPage(0); }} />}
    <GameStatus {...result} onRetry={result.reload} />
    {result.data && <>
      {(!notice || sync === "EMPTY" || result.data.totalElements > 0) && !(type === "EXPERIENCES" && result.data.totalElements === 0) &&
        <p className="mb-4 text-sm text-text-secondary">{t("total", { count: result.data.totalElements })}</p>}
      {notice && (result.data.totalElements === 0 || sync === "STALE" || sync === "UNAVAILABLE") &&
        <p role="status" className="py-4 text-text-secondary">{notice}</p>}
      {result.data.items.length === 0 ? (!notice || result.data.totalElements > 0) && type !== "EXPERIENCES" &&
        <p className="py-8 text-text-secondary">{t(type === "EASTER_EGGS" ? "easterEgg.empty" : "emptyModule")}</p> :
        <ul className="divide-y divide-border">
          {result.data.kind === "community" ? result.data.items.map((item) => <li key={item.id} className="py-5">
            <h3><button type="button" onClick={() => setContentId(item.id)} className="min-h-11 text-left font-display text-xl font-semibold text-brand-text underline-offset-4 hover:underline">{type === "EASTER_EGGS" ? t("easterEgg.reveal") : item.title}</button></h3>
            {type !== "EASTER_EGGS" && <p className="mt-2 max-w-prose whitespace-pre-wrap break-words leading-relaxed text-text-secondary">{item.excerpt}</p>}
          </li>) : result.data.items.map((item) => <AchievementItem key={item.id} item={item} />)}
        </ul>}
      <Pagination page={page} size={result.data.size} totalElements={result.data.totalElements} onChange={setPage} />
    </>}
  </div>;
}

export function GameModules({ gameId }: { gameId: string }) {
  const t = useTranslations("Game");
  const [type, setType] = useState<ModuleType>("ACHIEVEMENTS");
  return <section aria-labelledby="game-modules" className="border-t border-border pt-8">
    <h2 id="game-modules" className="font-display text-2xl font-semibold">{t("modules")}</h2>
    <div role="group" aria-label={t("modules")} className="my-6 flex flex-wrap gap-2">
      {moduleTypes.map((value) => <button key={value} type="button" aria-pressed={type === value} className={ovalChoiceClass} onClick={() => setType(value)}>{t(`types.${value}`)}</button>)}
    </div>
    {/* Masaüstünde kısa veya yüklenen sekme, sayfayı sabit kenar çubuğunun altına kadar kısaltmasın. */}
    <div className="lg:min-h-[calc(100dvh-4rem)]">
      {type === "EXPERIENCES" ? <GameExperiences gameId={gameId} /> : null}
      <ModuleContent key={`${gameId}/${type}`} gameId={gameId} type={type} />
    </div>
  </section>;
}
