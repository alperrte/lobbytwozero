"use client";
import { useCallback, useEffect, useRef, useState, useSyncExternalStore, type FormEvent, type ReactNode } from "react";
import { useFormatter, useTranslations } from "next-intl";
import { ConfirmDialog } from "@/shared/components/ui/confirm-dialog";
import { DateTimePicker } from "@/shared/components/ui/date-time-picker";
import { Select } from "@/shared/components/ui/select";
import { ApiHttpError } from "@/shared/lib/api/client";
import { useHardwareMutation } from "../hooks/use-hardware-query";
import { dealImageUrl, hardwareApi } from "../services/hardware-api";
import { checkDealImage, dealImageIssue, type DealImageIssue } from "../services/deal-image";
import { dealLinkImage, dealLinkText } from "../services/deal-link";
import { clearDealDraft, loadDealDraft, saveDealDraft, type DealDraft } from "../services/deal-draft";
import { safeExternalUrl } from "../schemas/hardware";
import { dealCategories, dealCurrencies, dealReportReasons, type DealCategory, type DealCurrency, type DealLinkPreview, type DealPost, type DealPostInput } from "../types/hardware";
import { DealCard } from "./deal-card";
import { DealImageField, useObjectUrl } from "./deal-image-field";
import { input, ovalButton, ovalPrimaryButton, Field, HardwareDialog, HardwareError } from "./hardware-ui";

const ovalInput = `${input} rounded-xl px-4 py-3`;
function toLocalInput(iso: string | null | undefined) {
  if (!iso) return "";
  const date = new Date(iso);
  const pad = (value: number) => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
const optional = (value: FormDataEntryValue | null) => {
  const text = String(value ?? "").trim();
  return text === "" ? undefined : text;
};
const price = (value: FormDataEntryValue | null) => {
  const text = optional(value)?.replace(",", ".");
  if (text === undefined) return undefined;
  const number = Number(text);
  return Number.isFinite(number) ? number : Number.NaN;
};
const finiteOrNull = (value: number | undefined) => (value === undefined || Number.isNaN(value) ? null : value);

type LinkState = "loading" | "filled" | "nothing" | "unsupported" | "unavailable" | "limit";

/** Önizleme kartını besleyen, yalnız metin alanlarının anlık görüntüsü. */
type Snapshot = { title: string; body: string; oldPrice: string; newPrice: string };

type BodyProps = { post?: DealPost; initial?: DealDraft; onChanged?: () => void; onDiscard?: () => void; onDone: () => void; onCancel: () => void };

function Section({ title, children }: { title: string; children: ReactNode }) {
  return <fieldset className="min-w-0 space-y-4 rounded-panel border border-border p-4 sm:p-5">
    <legend className="px-2 font-display text-base font-semibold">{title}</legend>
    {children}
  </fieldset>;
}

/**
 * Gönderi formu: düzenleme penceresi ve tam sayfa oluşturma ekranı aynı gövdeyi kullanır.
 * Bağlantı girilince sunucu, yalnız izinli mağazalardan sayfa başlığı/açıklaması/görselini getirir (OpenGraph); yalnız
 * boş alanlar doldurulur, kullanıcının yazdığı ya da seçtiği hiçbir şey ezilmez. Önizleme gelmezse form aynen çalışır.
 * Yeni gönderide taslak otomatik olarak yalnız bu tarayıcıda (24 saat) saklanır (görsel taslağa girmez).
 * Görsel isteğe bağlıdır: önce gönderi kaydedilir, sonra görsel ayrı uçla yüklenir. Görsel adımı başarısız olursa
 * gönderi tekrar oluşturulmaz; kullanıcı görseli yeniden dener ya da görselsiz devam eder.
 */
function DealPostFormBody({ post, initial, onChanged, onDiscard, onDone, onCancel }: BodyProps) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const mutation = useHardwareMutation(onChanged);
  const [category, setCategory] = useState<DealCategory>(post?.category ?? initial?.category ?? "OTHER");
  const [currency, setCurrency] = useState<DealCurrency>(post?.currency ?? initial?.currency ?? "TRY");
  const [formError, setFormError] = useState<string>();
  const [savedAt, setSavedAt] = useState<number | undefined>(initial?.savedAt);
  const [snapshot, setSnapshot] = useState<Snapshot>({
    title: post?.title ?? initial?.title ?? "", body: post?.body ?? initial?.body ?? "",
    oldPrice: String(post?.oldPrice ?? initial?.oldPrice ?? ""), newPrice: String(post?.newPrice ?? initial?.newPrice ?? "")
  });
  const [file, setFile] = useState<File>();
  const [removeImage, setRemoveImage] = useState(false);
  const [imageIssue, setImageIssue] = useState<DealImageIssue>();
  const [imageBusy, setImageBusy] = useState(false);
  const [saved, setSaved] = useState<DealPost>();
  const [confirming, setConfirming] = useState(false);
  const [linkState, setLinkState] = useState<LinkState>();
  const [createdAt] = useState(() => new Date().toISOString());
  const fileUrl = useObjectUrl(file);
  const formRef = useRef<HTMLFormElement>(null);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const drafting = !post;
  const initialEndsAt = post ? toLocalInput(post.endsAt) : initial?.endsAt ?? "";
  /** Geçmiş gün seçilemez; süresi dolmuş gönderinin kayıtlı günü düzenlemede geçerli kalır. */
  const [minEndsDay] = useState(() => {
    const today = toLocalInput(new Date().toISOString()).slice(0, 10);
    const saved = initialEndsAt.slice(0, 10);
    return saved && saved < today ? saved : today;
  });
  const busy = mutation.pending || imageBusy;
  /** Gönderi kaydedildi ama görsel adımı başarısız: metin alanları kilitlenir, yalnız görsel yeniden denenir. */
  const awaitingImage = saved !== undefined;
  const frozen = busy || awaitingImage;
  const existingImage = post?.image && !removeImage ? post : undefined;

  const persist = useCallback(() => {
    const form = formRef.current;
    if (!drafting || !form) return;
    const data = new FormData(form);
    const text = (name: string) => String(data.get(name) ?? "");
    setSavedAt(saveDealDraft({ category, currency, title: text("title"), body: text("body"),
      sourceUrl: text("sourceUrl"), oldPrice: text("oldPrice"), newPrice: text("newPrice"), endsAt: text("endsAt") }));
  }, [category, currency, drafting]);
  const schedule = useCallback(() => {
    clearTimeout(timer.current);
    timer.current = setTimeout(persist, 500);
  }, [persist]);
  // Kategori ve para birimi seçimi form `input` olayı üretmez; değişince taslak da güncellenir (ilk çizimde değil).
  const mounted = useRef(false);
  useEffect(() => {
    if (!mounted.current) { mounted.current = true; return; }
    if (drafting) schedule();
  }, [category, currency, drafting, schedule]);
  useEffect(() => () => clearTimeout(timer.current), []);
  /** Son denenen bağlantı (aynı adres tekrar sorulmaz) ve geç gelen yanıtı ayıklayan sıra numarası. */
  const triedLink = useRef(post?.sourceUrl ?? "");
  const linkSequence = useRef(0);
  const imageTaken = useRef(false);
  useEffect(() => { imageTaken.current = file !== undefined || existingImage !== undefined || removeImage; });
  useEffect(() => () => { linkSequence.current = -1; }, []);

  function syncSnapshot(form: HTMLFormElement) {
    const data = new FormData(form);
    const text = (name: string) => String(data.get(name) ?? "");
    setSnapshot({ title: text("title"), body: text("body"), oldPrice: text("oldPrice"), newPrice: text("newPrice") });
    if (drafting) schedule();
  }
  function cancelLink() {
    linkSequence.current += 1;
    setLinkState(undefined);
  }
  /** Yalnız boş alanları doldurur; en az bir alan dolduysa `true`. */
  function applyLink(preview: DealLinkPreview): boolean {
    const form = formRef.current;
    if (!form) return false;
    let applied = false;
    for (const [name, value] of [["title", dealLinkText(preview.title, 160)], ["body", dealLinkText(preview.description, 5000)]] as const) {
      const field = form.elements.namedItem(name) as HTMLInputElement | HTMLTextAreaElement | null;
      if (field && value && field.value.trim() === "") { field.value = value; applied = true; }
    }
    const image = imageTaken.current ? undefined : dealLinkImage(preview.image);
    if (image) { pickFile(image); applied = true; }
    if (applied) syncSnapshot(form);
    return applied;
  }
  async function previewLink(raw: string) {
    const url = raw.trim();
    if (url === triedLink.current || busy) return;
    triedLink.current = url;
    cancelLink();
    if (!safeExternalUrl(url)) return;
    const sequence = linkSequence.current;
    setLinkState("loading");
    let next: LinkState;
    try {
      const preview = await hardwareApi.dealLinkPreview(url);
      if (sequence !== linkSequence.current) return;
      next = preview.status === "UNSUPPORTED_HOST" ? "unsupported" : preview.status === "UNAVAILABLE" ? "unavailable" : applyLink(preview) ? "filled" : "nothing";
    } catch (error) {
      if (sequence !== linkSequence.current) return;
      triedLink.current = "";
      next = error instanceof ApiHttpError && error.status === 429 ? "limit" : "unavailable";
    }
    setLinkState(next);
  }
  function pickFile(next: File) {
    const issue = checkDealImage(next);
    if (issue) { setImageIssue(issue); return; }
    setImageIssue(undefined);
    setRemoveImage(false);
    setFile(next);
  }
  function dropImage() {
    setImageIssue(undefined);
    if (file) setFile(undefined); else setRemoveImage(true);
  }
  /** Görsel adımı: dosya varsa yükler/değiştirir, mevcut görsel kaldırıldıysa siler. Hata kullanıcıya anlaşılır nedenle döner. */
  async function syncImage(postId: string): Promise<boolean> {
    if (!file && !(removeImage && post?.image)) return true;
    setImageBusy(true);
    setImageIssue(undefined);
    try {
      if (file) await hardwareApi.putDealImage(postId, file); else await hardwareApi.deleteDealImage(postId);
      return true;
    } catch (error) {
      setImageIssue(dealImageIssue(error));
      return false;
    } finally {
      setImageBusy(false);
    }
  }

  /** Form değerlerini okur; fiyat ya da bağlantı geçersizse hatayı gösterir ve `undefined` döner. */
  function readForm(form: HTMLFormElement): DealPostInput | undefined {
    const data = new FormData(form);
    const oldPrice = price(data.get("oldPrice"));
    const newPrice = price(data.get("newPrice"));
    const sourceUrl = optional(data.get("sourceUrl"));
    const endsAtText = optional(data.get("endsAt"));
    if ((oldPrice !== undefined && Number.isNaN(oldPrice)) || (newPrice !== undefined && Number.isNaN(newPrice))) { setFormError(t("deals.form.priceInvalid")); return undefined; }
    if (sourceUrl !== undefined && !safeExternalUrl(sourceUrl)) { setFormError(t("deals.form.urlInvalid")); return undefined; }
    setFormError(undefined);
    const hasPrice = oldPrice !== undefined || newPrice !== undefined;
    return {
      category,
      title: String(data.get("title") ?? "").trim(),
      body: String(data.get("body") ?? "").trim(),
      // Formda alanı yoktur; düzenlemede sunucudaki değer korunur.
      sourceName: post?.sourceName ?? undefined,
      sourceUrl,
      oldPrice,
      newPrice,
      currency: hasPrice ? currency : undefined,
      endsAt: endsAtText === initialEndsAt && post?.endsAt ? post.endsAt
        : endsAtText ? new Date(endsAtText).toISOString() : undefined
    };
  }
  /** Yeni gönderi doğrudan yayımlanmaz: önce onay modalı açılır; düzenleme ve görsel yeniden denemesi onay istemez. */
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy) return;
    if (drafting && !saved) {
      if (!event.currentTarget.reportValidity() || !readForm(event.currentTarget)) return;
      cancelLink();
      setConfirming(true);
      return;
    }
    void publish(event.currentTarget);
  }
  async function publish(form: HTMLFormElement) {
    if (busy) return;
    cancelLink();
    let current = saved;
    if (!current) {
      const body = readForm(form);
      if (!body) return;
      current = await mutation.run(async () => {
        const response = await (post ? hardwareApi.updateDealPost(post.id, { ...body, postVersion: post.version }) : hardwareApi.createDealPost(body));
        if (drafting) { clearTimeout(timer.current); clearDealDraft(); }
        return response;
      });
      if (!current) return;
      setSaved(current);
    }
    if (await syncImage(current.id)) {
      if (file || removeImage) onChanged?.();
      onDone();
    }
  }
  function discard() {
    clearTimeout(timer.current);
    clearDealDraft();
    onDiscard?.();
  }

  const oldNumber = finiteOrNull(price(snapshot.oldPrice));
  const newNumber = finiteOrNull(price(snapshot.newPrice));
  const previewPost: DealPost = {
    id: post?.id ?? "preview", category, title: snapshot.title.trim() || t("deals.preview.titlePlaceholder"), body: snapshot.body.trim() || t("deals.preview.bodyPlaceholder"),
    sourceName: null, sourceUrl: null, oldPrice: oldNumber, newPrice: newNumber, currency: oldNumber !== null || newNumber !== null ? currency : null,
    endsAt: null, expired: false, status: "ACTIVE", upvoteCount: 0, downvoteCount: 0, commentCount: 0, viewerVoted: false, viewerVote: null, mine: false, version: 0, createdAt, updatedAt: createdAt,
    image: existingImage?.image ?? null
  };
  const imageError = imageIssue ? t(`deals.image.errors.${imageIssue}`) : undefined;
  const imageStatus = imageBusy ? t(file ? "deals.image.uploading" : "deals.image.removing")
    : awaitingImage && imageIssue ? t(post?.image ? "deals.image.savedImageIssue" : "deals.image.savedWithoutImage") : undefined;

  return <form ref={formRef} className="grid min-w-0 items-start gap-6 lg:grid-cols-[minmax(0,1fr)_20rem]" onSubmit={submit} onInput={(event) => syncSnapshot(event.currentTarget)}>
    <div className="min-w-0 space-y-5">
      <Section title={t("deals.form.imageSection")}>
        <DealImageField previewSrc={fileUrl ?? (existingImage ? dealImageUrl(existingImage) : undefined)} existing={file ? undefined : existingImage} pendingName={file?.name} error={imageError} status={imageStatus}
          disabled={busy} onPick={pickFile} onRemove={dropImage} />
      </Section>
      <Section title={t("deals.form.basicSection")}>
        <div className="space-y-2">
          <Field label={t("deals.form.sourceUrl")} hint={t("deals.form.sourceUrlHint")}>
            <input name="sourceUrl" type="url" inputMode="url" maxLength={2048} placeholder="https://" defaultValue={post?.sourceUrl ?? initial?.sourceUrl ?? ""} className={ovalInput} disabled={frozen}
              onBlur={(event) => void previewLink(event.currentTarget.value)}
              onPaste={(event) => { const field = event.currentTarget; setTimeout(() => void previewLink(field.value), 0); }} />
          </Field>
          <p role="status" aria-live="polite" className={`text-xs ${linkState === "filled" ? "text-success" : "text-text-secondary"}`}>{linkState ? t(`deals.form.link.${linkState}`) : null}</p>
        </div>
        <Field label={t("deals.form.category")}>
          <Select options={dealCategories.map((value) => ({ value, label: t(`deals.categories.${value}`) }))} value={category} onChange={(value) => setCategory(value as DealCategory)} disabled={frozen} />
        </Field>
        <Field label={t("deals.form.title")}>
          <input required name="title" minLength={3} maxLength={160} defaultValue={post?.title ?? initial?.title} className={ovalInput} disabled={frozen} />
        </Field>
        <Field label={t("deals.form.body")} hint={t("deals.form.bodyHint")}>
          <textarea required name="body" minLength={10} maxLength={5000} rows={6} defaultValue={post?.body ?? initial?.body} className={`${ovalInput} resize-y`} disabled={frozen} />
        </Field>
      </Section>
      <Section title={t("deals.form.infoSection")}>
        <div className="grid gap-4 sm:grid-cols-3">
          <Field label={t("deals.form.oldPrice")}>
            <input name="oldPrice" inputMode="decimal" defaultValue={post?.oldPrice ?? initial?.oldPrice ?? ""} className={ovalInput} disabled={frozen} />
          </Field>
          <Field label={t("deals.form.newPrice")}>
            <input name="newPrice" inputMode="decimal" defaultValue={post?.newPrice ?? initial?.newPrice ?? ""} className={ovalInput} disabled={frozen} />
          </Field>
          <Field label={t("deals.form.currency")}>
            <Select options={dealCurrencies.map((value) => ({ value, label: value }))} value={currency} onChange={(value) => setCurrency(value as DealCurrency)} disabled={frozen} />
          </Field>
        </div>
        <Field label={t("deals.form.endsAt")}>
          <DateTimePicker id="deal-ends-at" name="endsAt" defaultValue={initialEndsAt} min={minEndsDay} disabled={frozen} onValueChange={schedule}
            labels={{ placeholder: t("deals.form.datePicker.placeholder"), open: t("deals.form.datePicker.open"), dialog: t("deals.form.datePicker.dialog"),
              today: t("deals.form.datePicker.today"), clear: t("deals.form.datePicker.clear"), prevMonth: t("deals.form.datePicker.prevMonth"),
              nextMonth: t("deals.form.datePicker.nextMonth"), month: t("deals.form.datePicker.month"), year: t("deals.form.datePicker.year"),
              invalid: t.raw("deals.form.datePicker.invalid") as string, hour: t("deals.form.datePicker.hour"), minute: t("deals.form.datePicker.minute") }} />
        </Field>
      </Section>
      {formError ? <p role="alert" className="text-sm text-warning">{formError}</p> : null}
      <HardwareError error={mutation.error} messages={{
        409: { title: t("deals.errors.conflictTitle"), description: t("deals.errors.conflictDescription") },
        429: { title: t("deals.errors.limitTitle"), description: t("deals.errors.limitDescription") }
      }} />
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p role="status" className="text-xs text-text-secondary">
          {drafting ? savedAt ? t("deals.draft.saved", { time: format.dateTime(new Date(savedAt), { timeStyle: "short" }) }) : t("deals.draft.hint") : null}
        </p>
        <div className="flex flex-wrap justify-end gap-2">
          {drafting && !saved ? <button className={ovalButton} type="button" disabled={busy || savedAt === undefined} onClick={discard}>{t("deals.draft.discard")}</button> : null}
          {awaitingImage
            ? <button className={ovalButton} type="button" disabled={busy} onClick={onDone}>{t(post?.image ? "deals.image.returnToPost" : "deals.image.continueWithout")}</button>
            : <button className={ovalButton} type="button" disabled={busy} onClick={onCancel}>{t("common.cancel")}</button>}
          <button className={ovalPrimaryButton} disabled={busy}>{t(busy ? "common.saving" : awaitingImage ? "deals.image.retry" : post ? "common.save" : "deals.form.publish")}</button>
        </div>
      </div>
    </div>
    <aside className="hidden min-w-0 space-y-3 lg:block lg:sticky lg:top-4 @container" aria-label={t("deals.preview.title")}>
      <h2 className="font-display text-base font-semibold">{t("deals.preview.title")}</h2>
      <div className="pointer-events-none" aria-hidden="true">
        <DealCard post={previewPost} preview previewSrc={fileUrl} />
      </div>
    </aside>
    {confirming ? <ConfirmDialog title={t("deals.form.confirmTitle")} description={t("deals.form.confirmDescription")}
      confirmLabel={t("deals.form.confirmPublish")} cancelLabel={t("common.cancel")} busy={busy}
      onCancel={() => setConfirming(false)}
      onConfirm={() => { setConfirming(false); if (formRef.current) void publish(formRef.current); }} /> : null}
  </form>;
}

/** Düzenleme formu (yalnız mevcut gönderi); tam sayfada kullanılır. */
export function DealEditForm({ post, onClose, onSaved }: { post: DealPost; onClose: () => void; onSaved: () => void }) {
  return <DealPostFormBody post={post} onChanged={onSaved} onDone={onClose} onCancel={onClose} />;
}

/** Yeni gönderi: tam sayfa form. Önceki taslak (24 saat) tarayıcı depolamasından yüklenir; sunucuda saklanmaz. */
function DealCreateFormClient({ onCancel, onSaved }: { onCancel: () => void; onSaved: () => void }) {
  const t = useTranslations("Hardware");
  const format = useFormatter();
  const [{ draft, revision }, setDraftState] = useState(() => ({ draft: loadDealDraft(), revision: 0 }));
  return <>
    {draft ? <p role="status" className="mb-5 rounded-control border border-border bg-surface-elevated px-4 py-3 text-sm text-text-secondary">
      {t("deals.draft.restored", { time: format.dateTime(new Date(draft.savedAt), { dateStyle: "medium", timeStyle: "short" }) })}
    </p> : null}
    <DealPostFormBody key={revision} initial={draft} onDiscard={() => setDraftState({ draft: undefined, revision: revision + 1 })}
      onDone={onSaved} onCancel={onCancel} />
  </>;
}

const subscribeNever = () => () => undefined;
/** Taslak yalnız tarayıcıda okunur; sunucu çiziminde form çizilmez (hydration uyuşmazlığı olmaz). */
export function DealCreateForm(props: { onCancel: () => void; onSaved: () => void }) {
  const client = useSyncExternalStore(subscribeNever, () => true, () => false);
  return client ? <DealCreateFormClient {...props} /> : null;
}

/** Gönderi veya yorum raporu; sebep kümesi inceleme raporlarından farklıdır. */
export function DealReportForm({ postId, commentId, onClose }: { postId: string; commentId?: string; onClose: () => void }) {
  const t = useTranslations("Hardware");
  const mutation = useHardwareMutation();
  const [reason, setReason] = useState<string>(dealReportReasons[0]);
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const details = optional(new FormData(event.currentTarget).get("details"));
    await mutation.run(() => commentId ? hardwareApi.reportDealComment(postId, commentId, { reason, details }) : hardwareApi.reportDealPost(postId, { reason, details }));
  }
  const done = mutation.success;
  return <HardwareDialog title={t("deals.report.title")} onClose={onClose} busy={mutation.pending}>
    {done ? <>
      <p role="status" className="text-sm leading-6 text-text-secondary">{t("deals.report.done")}</p>
      <div className="flex justify-end"><button className={ovalPrimaryButton} type="button" onClick={onClose}>{t("common.close")}</button></div>
    </> : <form className="space-y-5" onSubmit={submit}>
      <Field label={t("deals.report.reason")}>
        <Select options={dealReportReasons.map((value) => ({ value, label: t(`deals.report.reasons.${value}`) }))} value={reason} onChange={setReason} disabled={mutation.pending} />
      </Field>
      <Field label={t("deals.report.details")}>
        <textarea name="details" maxLength={500} rows={3} className={`${ovalInput} resize-y`} disabled={mutation.pending} />
      </Field>
      <HardwareError error={mutation.error} messages={{
        400: { title: t("deals.report.ownTitle"), description: t("deals.report.ownDescription") },
        409: { title: t("deals.report.duplicateTitle"), description: t("deals.report.duplicateDescription") }
      }} />
      <div className="flex flex-wrap justify-end gap-2">
        <button className={ovalButton} type="button" disabled={mutation.pending} onClick={onClose}>{t("common.cancel")}</button>
        <button className={ovalPrimaryButton} disabled={mutation.pending}>{t("deals.report.send")}</button>
      </div>
    </form>}
  </HardwareDialog>;
}
