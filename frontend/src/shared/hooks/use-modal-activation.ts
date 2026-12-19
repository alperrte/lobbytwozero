"use client";

import { useEffect, type RefObject } from "react";
import { lockPageScroll } from "@/shared/lib/ui/scroll-lock";

/** Yerel modalı açar, kaydırmayı kilitler ve kapanınca odağı geri verir. */
export function useModalActivation(
  ref: RefObject<HTMLDialogElement | null>,
  initialFocus?: RefObject<HTMLElement | null> | string
) {
  useEffect(() => {
    const dialog = ref.current;
    if (!dialog) return;

    const previous = document.activeElement;
    dialog.showModal();
    const unlock = lockPageScroll();
    const target = typeof initialFocus === "string"
      ? dialog.querySelector<HTMLElement>(initialFocus)
      : initialFocus?.current;
    target?.focus();

    return () => {
      dialog.close();
      unlock();
      if (previous instanceof HTMLElement) previous.focus();
    };
  }, [ref, initialFocus]);
}
