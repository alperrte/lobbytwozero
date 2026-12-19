import type { ReactNode } from "react";

/** Önceki ve sonraki sayfa eylemlerini gösterir. Sayfa ve sorgu durumu çağıranda kalır. */
export function PageNavigation({ label, previous, next, onPrevious, onNext, hasPrevious, hasNext,
  className, buttonClassName, children }: {
  label: string;
  previous: string;
  next: string;
  onPrevious: () => void;
  onNext: () => void;
  hasPrevious: boolean;
  hasNext: boolean;
  className?: string;
  buttonClassName?: string;
  children?: ReactNode;
}) {
  return <nav aria-label={label} className={className}>
    <button type="button" className={buttonClassName} disabled={!hasPrevious} onClick={onPrevious}>{previous}</button>
    {children}
    <button type="button" className={buttonClassName} disabled={!hasNext} onClick={onNext}>{next}</button>
  </nav>;
}
