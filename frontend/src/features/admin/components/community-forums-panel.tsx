"use client";

import { useCallback, useEffect, useId, useState, type FormEvent } from "react";
import { communityAdminApi, ForumCreateForm, type CommunityForum } from "@/features/community";
import { Select } from "@/shared/components/ui/select";
import { adminErrorMessage } from "../services/admin-errors";
import { ModerationForm } from "./moderation-form";
import { formatDate } from "./deletion-requests-panel";
import { errorClass, inputClass, labelClass, linkButton, okClass, outlineButton, primaryButton } from "./ui";

/** Yönetim listesi sayfa boyutu (sayfa numaralı, imleçsiz uç). */
const PAGE_SIZE = 20;
/**
 * Başlık/açıklama sınırları Community forum formundaki `LIMITS.forumTitle`/`LIMITS.forumDescription` değerleriyle aynıdır;
 * panel Community'nin yalnız genel dışa aktarımlarını kullandığından değerler burada tekrar yazılır.
 */
const TITLE_MAX = 120;
const DESCRIPTION_MAX = 1000;

/** Durum süzgeci: boş = tümü. */
type Filter = "" | CommunityForum["status"];
/** Liste yükleme durumu: yükleniyor, hata (mesajla) ya da hazır (öğeler ve sonraki sayfa var mı). */
type Loaded = { status: "loading" } | { status: "error"; message: string } | { status: "ready"; items: CommunityForum[]; hasMore: boolean };

/**
 * Community forum yönetimi: gizliler dahil tüm forumlar. Gizleme/yeniden açma gerekçelidir ve denetim kaydına yazılır;
 * başlık/açıklama düzenleme ve yeni forum oluşturma mevcut moderatör uçlarıyla yapılır (oluşturma formu Topluluk →
 * Forumlar sayfasındakiyle aynıdır). Yetki kararı Community sunucusundadır (MODERATOR/ADMIN).
 *
 * Veri akışı: `communityAdminApi.forums` (sayfa numaralı, durum süzgeçli); süzgeç/sayfa/yeniden deneme değişince liste yeniden
 * okunur ve eski istek iptal edilir. Satır işlemleri güncel forumu listeye yerinde yazar (liste yeniden istenmez).
 * Metinler bilerek sabit Türkçedir: yönetim paneli dil önekli kökün dışındadır, `NextIntlClientProvider` içermez ve yalnız
 * Türkçe dahili araçtır; bu yüzden i18n anahtarına taşınmazlar.
 */
export function CommunityForumsPanel() {
  const [filter, setFilter] = useState<Filter>("");
  const [page, setPage] = useState(0);
  const [loaded, setLoaded] = useState<Loaded>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [creating, setCreating] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const filterId = useId();

  useEffect(() => {
    const controller = new AbortController();
    void (async () => {
      try {
        const result = await communityAdminApi.forums({ status: filter || null, page, size: PAGE_SIZE }, controller.signal);
        setLoaded({ status: "ready", items: result.items, hasMore: result.hasMore });
      } catch (error) {
        if (!controller.signal.aborted) setLoaded({ status: "error", message: adminErrorMessage(error) });
      }
    })();
    return () => controller.abort();
  }, [filter, page, attempt]);

  const reload = useCallback(() => {
    setLoaded({ status: "loading" });
    setAttempt((value) => value + 1);
  }, []);

  function replace(forum: CommunityForum) {
    setLoaded((current) =>
      current.status === "ready" ? { ...current, items: current.items.map((item) => (item.id === forum.id ? forum : item)) } : current
    );
  }

  return (
    <div className="flex flex-col gap-4">
      <p className="max-w-prose text-sm text-text-secondary">
        Oyun forumları. Gizlenen forum ve konuları kullanıcılara görünmez; yeniden açınca geri gelir. Gizleme ve açma
        gerekçesiyle denetim kaydına yazılır.
      </p>
      <div className="flex flex-wrap items-end gap-3">
        <div className="w-48">
          <label htmlFor={filterId} className={labelClass}>Forum durumu</label>
          <Select
            id={filterId}
            value={filter}
            onChange={(value) => {
              setFilter(value as Filter);
              setPage(0);
              setLoaded({ status: "loading" });
            }}
            options={[{ value: "", label: "Tümü" }, { value: "VISIBLE", label: "Yayında" }, { value: "HIDDEN", label: "Gizli" }]}
          />
        </div>
        <button type="button" onClick={reload} className={`${linkButton} ms-auto`}>Yenile</button>
        <button
          type="button"
          aria-expanded={creating}
          onClick={() => {
            setNotice(null);
            setCreating((value) => !value);
          }}
          className={primaryButton}
        >
          Yeni forum
        </button>
      </div>

      {creating ? (
        <section aria-label="Yeni forum" className="border border-border bg-surface p-4">
          <ForumCreateForm
            onCancel={() => setCreating(false)}
            onCreated={() => {
              setCreating(false);
              setNotice("Forum oluşturuldu.");
              setFilter("");
              setPage(0);
              reload();
            }}
          />
        </section>
      ) : null}
      {notice ? <p role="status" className={okClass}>{notice}</p> : null}

      {loaded.status === "loading" ? <p role="status" className={labelClass}>Forumlar yükleniyor…</p> : null}
      {loaded.status === "error" ? (
        <div className="flex flex-wrap items-center gap-3">
          <p role="alert" className={errorClass}>{loaded.message}</p>
          <button type="button" onClick={reload} className={linkButton}>Tekrar dene</button>
        </div>
      ) : null}
      {loaded.status === "ready" ? (
        loaded.items.length === 0 ? (
          <p className="border border-dashed border-border p-6 text-center font-mono text-xs uppercase tracking-[0.14em] text-text-secondary">Forum yok</p>
        ) : (
          <>
            <ul className="flex flex-col gap-2">
              {loaded.items.map((forum) => (
                <ForumRow key={forum.id} forum={forum} onChanged={replace} />
              ))}
            </ul>
            <div className="flex items-center justify-between gap-3">
              <button type="button" disabled={page === 0} onClick={() => { setLoaded({ status: "loading" }); setPage((value) => value - 1); }} className={outlineButton}>Önceki</button>
              <span className={labelClass}>Sayfa {page + 1}</span>
              <button type="button" disabled={!loaded.hasMore} onClick={() => { setLoaded({ status: "loading" }); setPage((value) => value + 1); }} className={outlineButton}>Sonraki</button>
            </div>
          </>
        )
      ) : null}
    </div>
  );
}

/**
 * Forum satırı: başlık, adres kısaltması, durum ve açıklama. "Düzenle" başlık/açıklama formunu, "Gizle/Yeniden aç" gerekçeli
 * moderasyon formunu açar (aynı anda yalnız biri); işlem başarısında satır bildirimi gösterilir.
 */
function ForumRow({ forum, onChanged }: { forum: CommunityForum; onChanged: (forum: CommunityForum) => void }) {
  const [mode, setMode] = useState<"closed" | "status" | "edit">("closed");
  const [notice, setNotice] = useState<string | null>(null);
  const hidden = forum.status === "HIDDEN";
  return (
    <li className={`border border-border border-l-2 bg-surface p-4 ${hidden ? "border-l-warning" : "border-l-success"}`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="break-words font-semibold text-text-primary">{forum.title}</p>
          <p className="mt-0.5 font-mono text-xs text-text-secondary">/{forum.slug} · {hidden ? "Gizli" : "Yayında"} · {formatDate(forum.createdAt)}</p>
          {forum.description ? <p className="mt-1 max-w-prose break-words text-sm text-text-secondary">{forum.description}</p> : null}
        </div>
        <div className="flex flex-wrap gap-2">
          <button type="button" aria-expanded={mode === "edit"} onClick={() => setMode((value) => (value === "edit" ? "closed" : "edit"))} className={outlineButton}>Düzenle</button>
          <button type="button" aria-expanded={mode === "status"} onClick={() => setMode((value) => (value === "status" ? "closed" : "status"))} className={hidden ? outlineButton : primaryButton}>
            {hidden ? "Yeniden aç" : "Gizle"}
          </button>
        </div>
      </div>
      {notice ? <p role="status" className={`${okClass} mt-3`}>{notice}</p> : null}
      {mode === "status" ? (
        <div className="mt-4 border-t border-border pt-4">
          <ModerationForm
            actions={[hidden ? "RESTORE" : "HIDE"]}
            submit={(action, reason) => communityAdminApi.moderateForum(forum.id, action, reason)}
            onDone={(action, next) => {
              onChanged(next);
              setMode("closed");
              setNotice(action === "HIDE" ? "Forum gizlendi." : "Forum yeniden yayında.");
            }}
          />
        </div>
      ) : null}
      {mode === "edit" ? (
        <div className="mt-4 border-t border-border pt-4">
          <ForumEditForm
            forum={forum}
            onCancel={() => setMode("closed")}
            onSaved={(next) => {
              onChanged(next);
              setMode("closed");
              setNotice("Forum güncellendi.");
            }}
          />
        </div>
      ) : null}
    </li>
  );
}

/**
 * Başlık/açıklama düzenleme formu. Başlık boş olamaz (en çok `LIMITS.forumTitle`), açıklama `LIMITS.forumDescription` ile sınırlıdır.
 * Sunucu boş açıklamayı "değişiklik yok" saydığından boş açıklama hiç gönderilmez.
 */
function ForumEditForm({ forum, onCancel, onSaved }: { forum: CommunityForum; onCancel: () => void; onSaved: (forum: CommunityForum) => void }) {
  const id = useId();
  const [title, setTitle] = useState(forum.title);
  const [description, setDescription] = useState(forum.description ?? "");
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!title.trim()) {
      setProblem("Başlık boş olamaz.");
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      // Sunucu boş açıklamayı "değişiklik yok" sayar; bu yüzden boş açıklama hiç gönderilmez.
      onSaved(await communityAdminApi.updateForum(forum.id, { title: title.trim(), description: description.trim() || undefined }));
    } catch (error) {
      setProblem(adminErrorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} noValidate className="flex flex-col gap-3">
      <label htmlFor={`${id}-title`} className="flex flex-col gap-1 text-sm">
        <span className={labelClass}>Başlık (en fazla {TITLE_MAX} karakter)</span>
        <input id={`${id}-title`} value={title} maxLength={TITLE_MAX} disabled={busy} onChange={(event) => setTitle(event.target.value)} className={inputClass} />
      </label>
      <label htmlFor={`${id}-description`} className="flex flex-col gap-1 text-sm">
        <span className={labelClass}>Açıklama (en fazla {DESCRIPTION_MAX} karakter; boş bırakılırsa mevcut açıklama korunur)</span>
        <textarea
          id={`${id}-description`}
          value={description}
          maxLength={DESCRIPTION_MAX}
          rows={3}
          disabled={busy}
          onChange={(event) => setDescription(event.target.value)}
          className="w-full rounded-sm border border-control-border bg-background px-3 py-2 text-text-primary focus-visible:border-accent focus-visible:outline-none"
        />
      </label>
      {problem ? <p role="alert" className={errorClass}>{problem}</p> : null}
      <div className="flex flex-wrap gap-2">
        <button type="submit" disabled={busy} className={primaryButton}>Kaydet</button>
        <button type="button" disabled={busy} onClick={onCancel} className={outlineButton}>Vazgeç</button>
      </div>
    </form>
  );
}
