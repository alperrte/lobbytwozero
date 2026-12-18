"use client";

import { useCallback, useEffect, useId, useState } from "react";
import {
  communityAdminApi,
  MODERATION_REASON_MAX,
  type AdminReportGroup,
  type AdminTarget,
  type CommunityReportReason,
  type ContentStatus,
  type ModerationAction,
  type ModerationTargetType,
  type ReportStatus
} from "@/features/community";
import { Select } from "@/shared/components/ui/select";
import { adminErrorMessage } from "../services/admin-errors";
import { formatDate } from "./deletion-requests-panel";
import { errorClass, labelClass, linkButton, okClass, outlineButton, primaryButton } from "./ui";

const PAGE_SIZE = 20;

export const reasonLabels: Record<CommunityReportReason, string> = {
  SPAM: "Spam",
  HARASSMENT: "Taciz",
  HATE_SPEECH: "Nefret söylemi",
  SEXUAL_CONTENT: "Cinsel içerik",
  VIOLENCE: "Şiddet",
  ILLEGAL_CONTENT: "Yasa dışı içerik",
  MISINFORMATION: "Yanlış bilgi",
  OTHER: "Diğer"
};

const statusLabels: Record<ContentStatus, string> = { VISIBLE: "Yayında", HIDDEN: "Gizli", DELETED: "Kaldırıldı" };
const reportStatusLabels: Record<ReportStatus, string> = { OPEN: "Açık", RESOLVED: "Çözüldü", DISMISSED: "Reddedildi" };
const typeLabels: Record<ModerationTargetType, string> = { POST: "Gönderi", COMMENT: "Yorum" };

const actionLabels: Record<ModerationAction, string> = {
  HIDE: "Gizle",
  RESTORE: "Yeniden yayınla",
  REMOVE: "Kaldır",
  DISMISS: "Raporu reddet"
};

const actionResults: Record<ModerationAction, string> = {
  HIDE: "İçerik gizlendi; açık raporlar çözüldü olarak kapandı.",
  RESTORE: "İçerik yeniden yayında.",
  REMOVE: "İçerik kaldırıldı; açık raporlar çözüldü olarak kapandı.",
  DISMISS: "Raporlar reddedildi; içerik değişmedi."
};

/** İçeriğin güncel durumuna uyan işlemler (sunucu aynı kuralı 409 ile uygular). */
export function availableActions(status: ContentStatus, openReports: number): ModerationAction[] {
  const actions: ModerationAction[] = [];
  if (status === "VISIBLE") actions.push("HIDE");
  if (status === "HIDDEN") actions.push("RESTORE");
  if (status !== "DELETED") actions.push("REMOVE");
  if (openReports > 0) actions.push("DISMISS");
  return actions;
}

type Queue = { status: "loading" } | { status: "error"; message: string } | { status: "ready"; items: AdminReportGroup[]; hasMore: boolean };

/**
 * Community moderasyon kuyruğu: raporlar içerik bazında gruplanır (en son raporlanan önce). Bir içerik seçilince içeriği
 * (gizli olsa da), raporları ve moderasyon geçmişi açılır; işlem zorunlu gerekçeyle uygulanır ve Community'nin denetim
 * kaydına yazılır. Yetki kararı Community sunucusundadır (MODERATOR/ADMIN). Açık rapor sayısı menü rozetine yazılır.
 */
export function CommunityReportsPanel({ onCount }: { onCount: (count: number | null) => void }) {
  const [status, setStatus] = useState<ReportStatus>("OPEN");
  const [type, setType] = useState<ModerationTargetType | "">("");
  const [page, setPage] = useState(0);
  const [queue, setQueue] = useState<Queue>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [selected, setSelected] = useState<{ type: ModerationTargetType; id: string } | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const statusId = useId();
  const typeId = useId();

  useEffect(() => {
    const controller = new AbortController();
    void (async () => {
      try {
        const result = await communityAdminApi.reportQueue({ status, targetType: type || null, page, size: PAGE_SIZE }, controller.signal);
        setQueue({ status: "ready", items: result.items, hasMore: result.hasMore });
        // Rozet yalnız açık raporların ilk sayfasından beslenir ("20+" ise en az 20 içerik bekliyor demektir).
        if (status === "OPEN" && !type && page === 0) onCount(result.items.length);
      } catch (error) {
        if (!controller.signal.aborted) setQueue({ status: "error", message: adminErrorMessage(error) });
      }
    })();
    return () => controller.abort();
  }, [status, type, page, attempt, onCount]);

  const reload = useCallback(() => {
    setQueue({ status: "loading" });
    setAttempt((value) => value + 1);
  }, []);

  // İşlem sonrası kuyruk eldeki liste görünür kalarak yenilenir; çözülen içerik açık kuyruktan düşer.
  const moderated = useCallback((message: string) => {
    setNotice(message);
    setSelected(null);
    setAttempt((value) => value + 1);
  }, []);

  function changeFilter(next: () => void) {
    next();
    setNotice(null);
    setPage(0);
    setSelected(null);
    setQueue({ status: "loading" });
  }

  return (
    <div className="flex flex-col gap-4">
      <p className="max-w-prose text-sm text-text-secondary">
        Topluluk gönderi ve yorum raporları. Gizle ve kaldır içerik sahibine görünmez olur; yeniden yayınla gizlenmiş içeriği
        açar; raporu reddet içeriği değiştirmez. Her işlem gerekçesiyle denetim kaydına yazılır.
      </p>
      <div className="flex flex-wrap items-end gap-3">
        <div className="w-48">
          <label htmlFor={statusId} className={labelClass}>Rapor durumu</label>
          <Select
            id={statusId}
            value={status}
            onChange={(value) => changeFilter(() => setStatus(value as ReportStatus))}
            options={(["OPEN", "RESOLVED", "DISMISSED"] as const).map((value) => ({ value, label: reportStatusLabels[value] }))}
          />
        </div>
        <div className="w-48">
          <label htmlFor={typeId} className={labelClass}>İçerik türü</label>
          <Select
            id={typeId}
            value={type}
            onChange={(value) => changeFilter(() => setType(value as ModerationTargetType | ""))}
            options={[{ value: "", label: "Tümü" }, { value: "POST", label: typeLabels.POST }, { value: "COMMENT", label: typeLabels.COMMENT }]}
          />
        </div>
        <button type="button" onClick={reload} className={`${linkButton} ms-auto`}>Yenile</button>
      </div>

      {notice ? <p role="status" className={okClass}>{notice}</p> : null}
      {queue.status === "loading" ? <p role="status" className={labelClass}>Raporlar yükleniyor…</p> : null}
      {queue.status === "error" ? (
        <div className="flex flex-wrap items-center gap-3">
          <p role="alert" className={errorClass}>{queue.message}</p>
          <button type="button" onClick={reload} className={linkButton}>Tekrar dene</button>
        </div>
      ) : null}
      {queue.status === "ready" ? (
        queue.items.length === 0 ? (
          <p className="border border-dashed border-border p-6 text-center font-mono text-xs uppercase tracking-[0.14em] text-text-secondary">
            {status === "OPEN" ? "Bekleyen rapor yok" : "Bu durumda rapor yok"}
          </p>
        ) : (
          <>
            <ul className="flex flex-col gap-2">
              {queue.items.map((group) => (
                <ReportRow
                  key={group.targetId}
                  group={group}
                  open={selected?.id === group.targetId}
                  onToggle={() => setSelected((current) => (current?.id === group.targetId ? null : { type: group.targetType, id: group.targetId }))}
                  onModerated={moderated}
                />
              ))}
            </ul>
            <div className="flex items-center justify-between gap-3">
              <button type="button" disabled={page === 0} onClick={() => { setSelected(null); setQueue({ status: "loading" }); setPage((value) => value - 1); }} className={outlineButton}>
                Önceki
              </button>
              <span className={labelClass}>Sayfa {page + 1}</span>
              <button type="button" disabled={!queue.hasMore} onClick={() => { setSelected(null); setQueue({ status: "loading" }); setPage((value) => value + 1); }} className={outlineButton}>
                Sonraki
              </button>
            </div>
          </>
        )
      ) : null}
    </div>
  );
}

function ReportRow({ group, open, onToggle, onModerated }: { group: AdminReportGroup; open: boolean; onToggle: () => void; onModerated: (message: string) => void }) {
  const detailId = useId();
  const reasons = Object.entries(group.reasons)
    .sort(([, a], [, b]) => (b ?? 0) - (a ?? 0))
    .map(([reason, count]) => `${reasonLabels[reason as CommunityReportReason] ?? reason} ×${count}`)
    .join(", ");
  return (
    <li className="border border-border border-l-2 border-l-primary bg-surface">
      <button
        type="button"
        aria-expanded={open}
        aria-controls={detailId}
        onClick={onToggle}
        className="flex w-full flex-col gap-2 p-4 text-start transition-colors hover:bg-surface-elevated focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-focus sm:flex-row sm:items-start sm:gap-4"
      >
        <span className="flex shrink-0 flex-col gap-1 sm:w-36">
          <span className={labelClass}>{typeLabels[group.targetType]}</span>
          <span className="text-sm text-text-primary">{group.targetStatus ? statusLabels[group.targetStatus] : "İçerik yok"}</span>
        </span>
        <span className="min-w-0 flex-1">
          <span className="block break-words text-sm text-text-primary [overflow-wrap:anywhere]">
            {group.preview ?? <span className="italic text-text-secondary">İçerik metni yok (silinmiş)</span>}
          </span>
          <span className="mt-1 block text-xs text-text-secondary">{reasons}</span>
        </span>
        <span className="flex shrink-0 flex-col gap-1 sm:items-end">
          <span className="font-mono text-sm font-semibold text-text-primary">{group.reportCount} rapor</span>
          <span className="text-xs text-text-secondary">{formatDate(group.lastReportedAt)}</span>
        </span>
      </button>
      {open ? (
        <div id={detailId} className="border-t border-border p-4">
          <TargetDetail type={group.targetType} id={group.targetId} onModerated={onModerated} />
        </div>
      ) : null}
    </li>
  );
}

type Detail = { status: "loading" } | { status: "error"; message: string } | { status: "ready"; target: AdminTarget };

function TargetDetail({ type, id, onModerated }: { type: ModerationTargetType; id: string; onModerated: (message: string) => void }) {
  const [detail, setDetail] = useState<Detail>({ status: "loading" });

  useEffect(() => {
    const controller = new AbortController();
    void (async () => {
      try {
        setDetail({ status: "ready", target: await communityAdminApi.target(type, id, controller.signal) });
      } catch (error) {
        if (!controller.signal.aborted) setDetail({ status: "error", message: adminErrorMessage(error) });
      }
    })();
    return () => controller.abort();
  }, [type, id]);

  if (detail.status === "loading") return <p role="status" className={labelClass}>İçerik yükleniyor…</p>;
  if (detail.status === "error") return <p role="alert" className={errorClass}>{detail.message}</p>;

  const target = detail.target;
  const openReports = target.reports.filter((report) => report.status === "OPEN").length;
  return (
    <div className="flex flex-col gap-4">
      <dl className="grid gap-3 text-sm sm:grid-cols-3">
        <div>
          <dt className={labelClass}>Durum</dt>
          <dd className="mt-1 text-text-primary">{statusLabels[target.status]}</dd>
        </div>
        <div>
          <dt className={labelClass}>Yazar hesabı</dt>
          <dd className="mt-1 break-all font-mono text-xs text-text-primary">{target.authorId}</dd>
        </div>
        <div>
          <dt className={labelClass}>Oluşturulma</dt>
          <dd className="mt-1 text-text-primary">{formatDate(target.createdAt)}</dd>
        </div>
      </dl>
      <div>
        <p className={labelClass}>İçerik</p>
        {target.title ? <p className="mt-1 font-semibold text-text-primary">{target.title}</p> : null}
        <p className="mt-1 max-h-64 overflow-y-auto whitespace-pre-wrap break-words border border-border bg-background p-3 text-sm text-text-primary [overflow-wrap:anywhere]">
          {target.body ?? "Kaldırılmış içeriğin metni gösterilmez."}
        </p>
      </div>
      <div>
        <p className={labelClass}>Raporlar ({target.reports.length})</p>
        <ul className="mt-2 flex flex-col gap-2">
          {target.reports.map((report) => (
            <li key={report.id} className="border border-border p-3 text-sm">
              <p className="text-text-primary">
                <span className="font-semibold">{reasonLabels[report.reason] ?? report.reason}</span>
                <span className="text-text-secondary"> · {reportStatusLabels[report.status]} · {formatDate(report.createdAt)}</span>
              </p>
              {report.detail ? <p className="mt-1 whitespace-pre-wrap break-words text-text-secondary [overflow-wrap:anywhere]">{report.detail}</p> : null}
            </li>
          ))}
        </ul>
      </div>
      {target.history.length > 0 ? (
        <div>
          <p className={labelClass}>Moderasyon geçmişi</p>
          <ul className="mt-2 flex flex-col gap-1 text-sm">
            {target.history.map((entry, index) => (
              <li key={`${entry.createdAt}-${index}`} className="text-text-primary">
                <span className="font-semibold">{actionLabels[entry.action]}</span>
                <span className="text-text-secondary"> · {formatDate(entry.createdAt)} · </span>
                <span className="break-words">{entry.reason}</span>
              </li>
            ))}
          </ul>
        </div>
      ) : null}
      <ModerationForm
        actions={availableActions(target.status, openReports)}
        submit={(action, reason) => communityAdminApi.moderate(type, id, action, reason)}
        onDone={(action) => onModerated(actionResults[action])}
      />
    </div>
  );
}

/** Gerekçeli işlem formu. "Kaldır" geri alınamadığı için iki adımlıdır. */
export function ModerationForm<T>({
  actions,
  submit,
  onDone
}: {
  actions: ModerationAction[];
  submit: (action: ModerationAction, reason: string) => Promise<T>;
  onDone: (action: ModerationAction, result: T) => void;
}) {
  const reasonId = useId();
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const [confirmRemove, setConfirmRemove] = useState(false);

  if (actions.length === 0) return <p className={labelClass}>Bu içerik için uygulanabilir işlem yok.</p>;

  async function run(action: ModerationAction) {
    if (!reason.trim()) {
      setProblem("Gerekçe zorunludur.");
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      const result = await submit(action, reason.trim());
      setReason("");
      setConfirmRemove(false);
      onDone(action, result);
    } catch (error) {
      setProblem(adminErrorMessage(error));
      setConfirmRemove(false);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <label htmlFor={reasonId} className="flex flex-col gap-1 text-sm">
        <span className={labelClass}>Gerekçe (zorunlu, en fazla {MODERATION_REASON_MAX} karakter)</span>
        <textarea
          id={reasonId}
          value={reason}
          maxLength={MODERATION_REASON_MAX}
          rows={2}
          disabled={busy}
          onChange={(event) => setReason(event.target.value)}
          className="w-full rounded-sm border border-control-border bg-background px-3 py-2 text-text-primary focus-visible:border-accent focus-visible:outline-none"
        />
      </label>
      {problem ? <p role="alert" className={errorClass}>{problem}</p> : null}
      {confirmRemove ? (
        <div className="flex flex-col gap-2">
          <p className={errorClass}>Kaldırma geri alınamaz: içerik ve görselleri kalıcı olarak yayından kalkar.</p>
          <div className="flex flex-wrap gap-2">
            <button type="button" disabled={busy} onClick={() => void run("REMOVE")} className={primaryButton}>Evet, kaldır</button>
            <button type="button" disabled={busy} onClick={() => setConfirmRemove(false)} className={outlineButton}>Vazgeç</button>
          </div>
        </div>
      ) : (
        <div className="flex flex-wrap gap-2">
          {actions.map((action) => (
            <button
              key={action}
              type="button"
              disabled={busy}
              onClick={() => (action === "REMOVE" ? setConfirmRemove(true) : void run(action))}
              className={action === "HIDE" || action === "REMOVE" ? primaryButton : outlineButton}
            >
              {actionLabels[action]}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
