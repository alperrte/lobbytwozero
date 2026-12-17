"use client";

import { usePathname } from "next/navigation";
import { globalErrorLocale, globalErrorMessages } from "@/shared/lib/i18n/global-error-messages";
import "./globals.css";

/**
 * Kök layout çöktüğünde açılan son çare hata sayfası; `[locale]/error.tsx` bu durumu yakalayamaz. Kök layout'un yerine geçtiği
 * için kendi `<html>`/`<body>`'sini kurar ve next-intl'e dayanmaz (bkz. global-error-messages.ts). Hata ayrıntısı gösterilmez;
 * yalnız sunucu logundaki kaydı bulmaya yarayan `digest` kodu yazılır.
 */
export default function GlobalError({ error, retry }: { error: unknown; retry: () => void }) {
  const locale = globalErrorLocale(usePathname());
  const t = globalErrorMessages[locale];
  const digest = error instanceof Error && "digest" in error && typeof error.digest === "string" ? error.digest : null;

  return (
    <html lang={locale}>
      <body>
        <title>{t.title}</title>
        <main
          role="alert"
          className="mx-auto flex min-h-dvh max-w-xl flex-col items-start justify-center gap-4 px-6"
        >
          <h1 className="font-display text-3xl font-bold text-text-primary">{t.title}</h1>
          <p className="text-text-secondary">{t.description}</p>
          <div className="flex flex-wrap gap-3">
            <button
              type="button"
              onClick={retry}
              className="inline-flex h-11 cursor-pointer items-center rounded-xl bg-primary px-5 font-display text-sm font-semibold text-primary-foreground hover:bg-secondary focus-visible:outline-2 focus-visible:outline-focus"
            >
              {t.retry}
            </button>
            {/* Yönlendirici de bozulmuş olabileceği için tam sayfa yenileyen düz bağlantı kullanılır. */}
            <a
              href={`/${locale}`}
              className="inline-flex h-11 items-center rounded-xl border border-control-border px-5 font-display text-sm font-semibold text-text-primary hover:bg-surface-elevated focus-visible:outline-2 focus-visible:outline-focus"
            >
              {t.home}
            </a>
          </div>
          {digest ? (
            <p className="text-xs text-text-secondary">
              {t.reference}: <code>{digest}</code>
            </p>
          ) : null}
        </main>
      </body>
    </html>
  );
}
