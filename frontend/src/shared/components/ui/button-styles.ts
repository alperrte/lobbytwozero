import { cn } from "@/shared/utils/cn";

/**
 * Ortak düğme görünümü (LTZ tasarım standardı §4): yalnız semantik tokenlar.
 * - `primary`: marka kırmızısı dolgu, beyaz metin (≈4,75:1) — sayfadaki ana eylem.
 * - `secondary`: koyu yüzey, ince kenarlık; hover'da kırmızı kenar vurgusu.
 * - `ghost`: dolgusuz; hover'da ikincil yüzey.
 * Pasif hâl (`disabled` veya `aria-disabled`) kontrastı düşürür ve etkileşimi kapatır.
 */
export type ButtonVariant = "primary" | "secondary" | "ghost";
export type ButtonSize = "sm" | "md";

const base =
  "inline-flex min-w-0 items-center justify-center gap-2 rounded-control font-semibold whitespace-nowrap transition-[background-color,border-color,color,box-shadow] duration-(--ltz-motion-control) ease-out disabled:cursor-not-allowed disabled:opacity-55 aria-disabled:cursor-not-allowed aria-disabled:opacity-55 motion-reduce:transition-none";

const variants: Record<ButtonVariant, string> = {
  primary:
    "bg-primary text-primary-foreground hover:bg-primary/88 hover:shadow-[0_0_0_3px_color-mix(in_srgb,var(--ltz-primary)_22%,transparent)] disabled:hover:bg-primary disabled:hover:shadow-none aria-disabled:hover:bg-primary aria-disabled:hover:shadow-none",
  secondary:
    "border border-border bg-surface-elevated text-text-primary hover:border-primary/60 disabled:hover:border-border aria-disabled:hover:border-border",
  ghost:
    "text-text-secondary hover:bg-surface-elevated hover:text-text-primary disabled:hover:bg-transparent aria-disabled:hover:bg-transparent"
};

const sizes: Record<ButtonSize, string> = {
  sm: "h-9 px-3 text-sm",
  md: "h-10 px-4 text-sm"
};

export function buttonClass(variant: ButtonVariant, size: ButtonSize = "md", className?: string): string {
  return cn(base, variants[variant], sizes[size], className);
}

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
 * `iconOnly` ya da renkleri çağırana bırakan `ovalButtonFrame` kullanılır.
 * `aria-busy="true"` verilen düğme `cursor-progress` gösterir; pasif hâl taban sınıfta tanımlıdır. Basılı hâl 1px aşağı kayma ile gösterilir.
 */
export type OvalButtonVariant = "primary" | "secondary" | "outline" | "ghost" | "quiet" | "destructive" | "icon";
export type OvalButtonSize = "default" | "compact";

const ovalBase = "inline-flex items-center justify-center gap-2 rounded-xl border text-sm font-semibold transition-colors duration-(--ltz-motion-control) focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus active:translate-y-px motion-reduce:active:translate-y-0 disabled:cursor-not-allowed disabled:opacity-50 aria-busy:cursor-progress aria-busy:disabled:cursor-progress motion-reduce:transition-none";

const ovalVariants: Record<OvalButtonVariant, string> = {
  primary: "border-primary bg-primary text-primary-foreground hover:bg-secondary",
  secondary: "border-control-border bg-surface text-text-primary hover:bg-surface-elevated",
  outline: "border-control-border bg-transparent text-text-primary hover:bg-surface-elevated",
  ghost: "border-transparent bg-transparent text-text-primary hover:bg-surface-elevated",
  quiet: "border-transparent bg-transparent text-text-secondary hover:bg-surface-elevated hover:text-text-primary",
  destructive: "border-primary/40 bg-primary/10 text-brand-text hover:border-primary hover:bg-primary/15",
  icon: "border-control-border bg-surface text-text-primary hover:bg-surface-elevated"
};

const ovalSizes: Record<OvalButtonSize, string> = {
  default: "min-h-11 px-5 py-2",
  compact: "min-h-10 px-4 py-1.5"
};
const iconSizes: Record<OvalButtonSize, string> = {
  default: "size-11 p-0",
  compact: "size-10 p-0"
};

export function ovalButtonClass({ variant = "secondary", size = "default", iconOnly = false, className }: { variant?: OvalButtonVariant; size?: OvalButtonSize; iconOnly?: boolean; className?: string } = {}): string {
  return cn(ovalBase, ovalVariants[variant], variant === "icon" || iconOnly ? iconSizes[size] : ovalSizes[size], className);
}

/** Renksiz düğme iskeleti (şekil, ölçü, odak, durumlar). Renk durumu kendisi belirleyen düğmeler (oylar) için. */
export function ovalButtonFrame(size: OvalButtonSize = "default"): string {
  return cn(ovalBase, ovalSizes[size]);
}
