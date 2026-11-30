import type { ReactNode } from "react";

export type ViewMode = "grid" | "list";

const icon = (children: ReactNode) => <svg viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">{children}</svg>;
const gridIcon = icon(<><rect x="3" y="3" width="7" height="7" /><rect x="14" y="3" width="7" height="7" /><rect x="3" y="14" width="7" height="7" /><rect x="14" y="14" width="7" height="7" /></>);
const listIcon = icon(<path d="M4 6h16M4 12h16M4 18h16" />);
const button = (active: boolean, fill: boolean) => `inline-flex items-center gap-2 px-3 text-sm font-semibold ${fill ? "h-full flex-1 justify-center" : "min-h-11"} focus-visible:outline-2 focus-visible:outline-focus ${active ? "bg-primary text-primary-foreground" : "bg-transparent text-text-secondary hover:text-text-primary"}`;

type Props = { value: ViewMode; onChange: (value: ViewMode) => void; groupLabel: string; gridLabel: string; listLabel: string; fill?: boolean };

/** Izgara/Liste seçici: ikon yanında görünür metin taşır; kampanyalar ve performans akışı ortak kullanır. */
export function ViewToggle({ value, onChange, groupLabel, gridLabel, listLabel, fill = false }: Props) {
  return <div role="group" aria-label={groupLabel} className={fill ? "flex h-10 w-full overflow-hidden rounded-xl border border-transparent bg-surface-elevated" : "inline-flex overflow-hidden rounded-control border border-control-border bg-surface"}>
    <button type="button" className={button(value === "grid", fill)} aria-pressed={value === "grid"} onClick={() => onChange("grid")}>{gridIcon}<span>{gridLabel}</span></button>
    <button type="button" className={button(value === "list", fill)} aria-pressed={value === "list"} onClick={() => onChange("list")}>{listIcon}<span>{listLabel}</span></button>
  </div>;
}
