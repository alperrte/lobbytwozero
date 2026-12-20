"use client";

import { useLayoutEffect } from "react";
import { usePathname } from "next/navigation";

/** Animates the new page content while leaving the navigation shell mounted. */
export function PageTransition() {
  const pathname = usePathname();

  useLayoutEffect(() => {
    if (!pathname) return;

    const main = document.querySelector("main");
    const motion = window.matchMedia("(prefers-reduced-motion: reduce)");
    if (motion.matches || typeof main?.animate !== "function") return;

    const tokens = getComputedStyle(main);
    const time = tokens.getPropertyValue("--ltz-motion-page").trim();
    const duration = Number.parseFloat(time) * (time.endsWith("ms") ? 1 : 1000);
    if (!(duration > 0)) return;

    const animation = main.animate([{ opacity: 0.78 }, { opacity: 1 }], {
      id: "ltz-page-enter",
      duration,
      easing: tokens.getPropertyValue("--ltz-motion-page-easing").trim() || "ease-out"
    });
    function onMotionChange(event: MediaQueryListEvent) {
      if (event.matches) animation.cancel();
    }
    motion.addEventListener("change", onMotionChange);
    return () => {
      motion.removeEventListener("change", onMotionChange);
      animation.cancel();
    };
  }, [pathname]);

  return null;
}
