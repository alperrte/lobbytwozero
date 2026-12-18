import { cn } from "@/shared/utils/cn";

/**
 * Hardware özelliğinin tek düğme sistemi. Ölçü standardı gerçek tarayıcıda "Değerlendirmelerim" düğmesinden alınmıştır:
 * 12px yuvarlak (`rounded-xl`), 44px yükseklik (`min-h-11`), 8px 20px dolgu, 14/20 yazı 600 ağırlık, 1px kenarlık,
 * 8px boşluk, 150ms renk geçişi ve 2px/2px odak halkası. Başka yarıçap veya yükseklik uydurulmaz; yalnız renk (variant)
 * ve gerektiğinde `compact` boyutu değişir.
 *
 * - `primary`: marka kırmızısı dolgu (ana eylem).
 * - `secondary`: yüzey zemin, kontrol kenarlığı (varsayılan; eski `ovalButton`).
 * - `outline`: saydam zemin, kontrol kenarlığı.
 * - `ghost`: kenarlık görünmez, hover'da yükseltilmiş yüzey.
 * - `quiet`: `ghost` gibi; metin ikincil renkte, hover'da birincil (yorum ve kart üzerindeki ikincil eylemler).
 * - `destructive`: yıkıcı eylem; mevcut `dangerMenuItemClass` ile aynı semantik tokenlar (`primary` + `brand-text`). Hover
 *   zemini `primary/15`: `/20` açık temada metin kontrastını 4,24:1 değerine düşürüyordu (WCAG 1.4.3 için 4,5:1 gerekir).
 * - `icon`: yalnız ikonlu düğme; 44x44, aynı yarıçap. `aria-label` zorunludur (çağıran verir). Başka bir varyant da
 *   `iconOnly` ile aynı kare ölçüyü alır.
 *
 * `compact` (40px): araç çubuğunda 40px'lik `SearchField` (md) ile aynı yükseklikte hizalanmak içindir; yarıçap aynıdır.
 * `cn` sınıfları yalnız birleştirir, çakışanı ayıklamaz: `className` ile ölçü veya renk ezilmez; bunun için varyant,
 * `iconOnly` ya da renkleri çağırana bırakan `hardwareButtonFrame` kullanılır.
 * `aria-busy="true"` verilen düğme `cursor-progress` gösterir; pasif hâl taban sınıfta tanımlıdır. Basılı hâl 1px aşağı kayma ile gösterilir.
 */
export type HardwareButtonVariant = "primary" | "secondary" | "outline" | "ghost" | "quiet" | "destructive" | "icon";
export type HardwareButtonSize = "default" | "compact";

const base = "inline-flex items-center justify-center gap-2 rounded-xl border text-sm font-semibold transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus active:translate-y-px disabled:cursor-not-allowed disabled:opacity-50 aria-busy:cursor-progress aria-busy:disabled:cursor-progress motion-reduce:transition-none";

const variants: Record<HardwareButtonVariant, string> = {
  primary: "border-primary bg-primary text-primary-foreground hover:bg-secondary",
  secondary: "border-control-border bg-surface text-text-primary hover:bg-surface-elevated",
  outline: "border-control-border bg-transparent text-text-primary hover:bg-surface-elevated",
  ghost: "border-transparent bg-transparent text-text-primary hover:bg-surface-elevated",
  quiet: "border-transparent bg-transparent text-text-secondary hover:bg-surface-elevated hover:text-text-primary",
  destructive: "border-primary/40 bg-primary/10 text-brand-text hover:border-primary hover:bg-primary/15",
  icon: "border-control-border bg-surface text-text-primary hover:bg-surface-elevated"
};

const sizes: Record<HardwareButtonSize, string> = {
  default: "min-h-11 px-5 py-2",
  compact: "min-h-10 px-4 py-1.5"
};
const iconSizes: Record<HardwareButtonSize, string> = {
  default: "size-11 p-0",
  compact: "size-10 p-0"
};

export function hardwareButtonClass({ variant = "secondary", size = "default", iconOnly = false, className }: { variant?: HardwareButtonVariant; size?: HardwareButtonSize; iconOnly?: boolean; className?: string } = {}): string {
  return cn(base, variants[variant], variant === "icon" || iconOnly ? iconSizes[size] : sizes[size], className);
}

/** Renksiz düğme iskeleti (şekil, ölçü, odak, durumlar). Renk durumu kendisi belirleyen düğmeler (oylar) için. */
export function hardwareButtonFrame(size: HardwareButtonSize = "default"): string {
  return cn(base, sizes[size]);
}
