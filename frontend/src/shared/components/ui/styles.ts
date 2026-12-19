/** Navbar kontrolleri çerçevesizdir; ayrım dolgu rengi ve hover ile yapılır (kırmızı vurgu yalnız navbar kenarında ve odakta). */
export const controlFrameClass = "transition-colors duration-(--ltz-motion-control) motion-reduce:transition-none ease-out";

/**
 * Kabuk bileşenlerinin paylaştığı Tailwind sınıf dizileri (yalnız semantik tokenlar).
 * Varsayılan hâli sadedir (dolgusuz); hover hafif yüzey, açık menü (aria-expanded) ise
 * daha belirgin yüzey + nötr halka ile hover'dan ayrışır.
 */
export const iconButtonClass = `inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-xl text-text-secondary hover:bg-surface-elevated/70 hover:text-text-primary aria-expanded:bg-surface-elevated aria-expanded:text-text-primary aria-expanded:ring-1 aria-expanded:ring-inset aria-expanded:ring-border sm:h-10 sm:w-10 ${controlFrameClass}`;

/** Navbar açılır paneli: mobilde başlığın tam genişliği, sm ve üstünde tetikleyiciye hizalı kart. */
export const popoverPanelClass =
  "absolute inset-x-0 top-full z-40 mt-2 rounded-xl border border-border bg-surface p-2 shadow-popover animate-pop-in sm:inset-x-auto sm:end-0";

export const menuItemClass =
  "flex min-h-10 w-full items-center gap-3 rounded-lg px-3 py-2 text-start text-sm font-medium text-text-primary transition-colors duration-(--ltz-motion-control) motion-reduce:transition-none hover:bg-surface-elevated focus-visible:bg-surface-elevated aria-disabled:cursor-default aria-disabled:text-text-secondary aria-disabled:hover:bg-transparent";

/** Çıkış satırı: marka kırmızısıyla vurgulu (metin için kontrastlı `brand-text` türevi). */
export const dangerMenuItemClass =
  "flex min-h-10 w-full items-center gap-3 rounded-lg border border-primary/40 bg-primary/10 px-3 py-2 text-start text-sm font-semibold text-brand-text transition-colors duration-(--ltz-motion-control) motion-reduce:transition-none hover:border-primary hover:bg-primary/20 focus-visible:bg-primary/20 aria-disabled:cursor-default";

/**
 * LTZ oval kontrol yüzeyi (SearchField, Select, MultiSelect). Ölçüler Donanımlar kataloğunun arama/filtre alanından
 * alınmıştır: 12px yuvarlak, zemin yüzeyden bir ton açık, kenarlık hover'da nötr, odakta/açıkken marka kırmızısı.
 * Host `relative` olduğu için içine `<CardSnake trigger="hover" />` konabilir. Ayrıntı: `frontend/frontend-layout.md` §3.
 */
export const ovalControlClass =
  "relative w-full min-w-0 rounded-xl border border-transparent bg-[var(--ltz-select-bg,var(--ltz-surface-elevated))] text-text-primary transition-colors duration-(--ltz-motion-control) motion-reduce:transition-none ease-out hover:border-control-border focus-visible:border-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus disabled:cursor-not-allowed disabled:opacity-60 aria-expanded:border-primary";

/** Oval kontrol yükseklikleri: `md` varsayılan (40px), `sm` yoğun satırlar (36px, ör. tarih seçici). */
export const ovalControlSize = { sm: "h-9 px-3 text-xs", md: "h-10 px-3.5 text-sm" } as const;

/** Standart panel yüzeyi. Boyut ve içerik boşluklarını çağıran belirler. */
export const panelSurfaceClass = "rounded-panel border border-border bg-surface";

export const ovalTextInputClass = `${ovalControlClass} ${ovalControlSize.md} placeholder:text-text-secondary aria-invalid:border-primary`;
export const ovalTextareaClass = `${ovalControlClass} block resize-y px-3.5 py-2.5 text-sm leading-6 placeholder:text-text-secondary`;
