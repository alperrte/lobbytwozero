"use client";

import { useEffect, useId, useRef, useState, type FormEvent } from "react";
import { useTranslations } from "next-intl";
import { hardwareButtonClass } from "@/features/hardware";
import { Icon } from "@/shared/components/ui/icons";
import { ModalDialog } from "@/shared/components/ui/modal-dialog";
import { Link } from "@/shared/lib/i18n/navigation";
import { useRecommendationQuery } from "../../hooks/use-recommendation-query";
import { useGenerateRun, useLatestRun } from "../../hooks/use-runs";
import { GAME_SIZE_OPTIONS, PLATFORM_PATTERN, clampSize, optionalCode } from "../../schemas/filters";
import { enrichmentApi } from "../../services/enrichment-api";
import { InlineError, RecommendationEmpty, RecommendationError, RecommendationSkeleton, SectionHeading } from "../recommendation-ui";
import { GameFilters, type GameFilterValue } from "./game-filters";
import { GameRunView, RunMeta } from "./game-run-view";

/** Üretme düğmesinin metni: bekleme, sunucu geri sayımı veya normal eylem. */
export function GenerateLabel({ pending, cooldown, idle }: { pending: boolean; cooldown: number; idle: string }) {
  const t = useTranslations("Recommendation.common");
  if (pending) return <>{t("working")}</>;
  if (cooldown > 0) return <>{t("retryIn", { seconds: cooldown })}</>;
  return <>{idle}</>;
}

/**
 * Kişisel oyun önerileri. Sayfa açılışında profil tercihleri ve son kayıtlı çalışma okunur; yeni öneri yalnız
 * "Yeni öneri oluştur" penceresindeki "Oluştur" ile üretilir (her üretim geçmişe yazılır ve dakikalık kotadan düşer).
 * Pencereyi açmak istek göndermez; filtreler pencere kapanıp açılsa da korunur.
 */
export function GamesScreen() {
  const t = useTranslations("Recommendation.games");
  const common = useTranslations("Recommendation.common");
  const resultId = useId();
  const preferenceHintId = useId();
  const noteId = useId();
  const resultSection = useRef<HTMLElement>(null);
  const focusResultOnClose = useRef(false);
  const preferences = useRecommendationQuery("games:favorite-genres", enrichmentApi.hasFavoriteGenres);
  const latest = useLatestRun();
  const generator = useGenerateRun();
  const [open, setOpen] = useState(false);
  const [filters, setFilters] = useState<GameFilterValue>({ genre: "", platform: "", size: 12 });
  const run = generator.run ?? latest.data ?? null;
  const fresh = generator.run !== undefined;
  const usesCatalog = preferences.data === false;

  // Pencere kapanınca ModalDialog odağı açan düğmeye geri verir (unmount temizliği); sonuç alanına odak bundan SONRA taşınır.
  useEffect(() => {
    if (open || !focusResultOnClose.current) return;
    focusResultOnClose.current = false;
    resultSection.current?.focus();
  }, [open]);

  async function generate(event: FormEvent) {
    event.preventDefault();
    const result = await generator.generate({
      genre: optionalCode(filters.genre),
      platform: optionalCode(filters.platform, PLATFORM_PATTERN),
      size: clampSize("games", filters.size)
    });
    // Hata olursa pencere açık kalır ve hata orada görünür; yalnız başarıda kapanıp sonuca gidilir.
    if (result?.ok) {
      focusResultOnClose.current = true;
      setOpen(false);
    }
  }

  const blocked = generator.pending || generator.cooldown > 0;

  return <div className="space-y-6">
    <section ref={resultSection} tabIndex={-1} aria-labelledby={resultId} aria-busy={latest.loading && !generator.run} className="scroll-mt-24">
      <SectionHeading id={resultId} title={fresh ? t("freshTitle") : t("latestTitle")} action={<>
        <Link href="/for-you/history" className={hardwareButtonClass({ variant: "ghost", size: "compact" })}><Icon name="clock" className="size-4" />{t("openHistory")}</Link>
        <button type="button" className={hardwareButtonClass({ variant: "primary", size: "compact" })} aria-haspopup="dialog" onClick={() => setOpen(true)}>
          <Icon name="sparkles" className="size-4" />
          {t("generateTitle")}
        </button>
      </>} />
      {run ? <div className="mb-5"><RunMeta run={run} /></div> : null}
      {run
        ? <GameRunView key={run.runId} run={run} fresh={fresh} />
        : latest.loading
          ? <RecommendationSkeleton count={3} />
          : latest.error
            ? <RecommendationError error={latest.error} retry={latest.reload} />
            : <RecommendationEmpty icon="sparkles" title={t("noRunTitle")} description={t("noRunDescription")} />}
    </section>

    {open ? <ModalDialog title={t("generateTitle")} description={t("generateDescription")} onClose={() => setOpen(false)} dismissible={!generator.pending} closeLabel={common("close")}>
      <form onSubmit={(event) => void generate(event)} className="space-y-4">
        <GameFilters value={filters} onChange={setFilters} sizes={GAME_SIZE_OPTIONS} disabled={generator.pending} layout="stack" />
        {usesCatalog ? <div className="flex flex-wrap items-center gap-x-3 gap-y-2">
          <p id={preferenceHintId} role="status" className="text-sm text-text-secondary">{t("missingFavoriteGenres")}</p>
          <Link href="/profile/edit" className={hardwareButtonClass({ variant: "secondary", size: "compact" })}>{t("editProfile")}</Link>
        </div> : null}
        <p id={noteId} className="text-xs leading-5 text-text-secondary">{t("generateNote")}</p>
        <InlineError error={generator.error} />
        <div className="flex flex-wrap justify-end gap-3">
          <button type="button" className={hardwareButtonClass({ variant: "outline" })} disabled={generator.pending} onClick={() => setOpen(false)}>{common("cancel")}</button>
          <button type="submit" className={hardwareButtonClass({ variant: "primary" })} disabled={blocked} aria-busy={generator.pending} aria-describedby={usesCatalog ? `${preferenceHintId} ${noteId}` : noteId}>
            <Icon name="sparkles" className="size-4" />
            <GenerateLabel pending={generator.pending} cooldown={generator.cooldown} idle={t("generate")} />
          </button>
        </div>
      </form>
    </ModalDialog> : null}
  </div>;
}
