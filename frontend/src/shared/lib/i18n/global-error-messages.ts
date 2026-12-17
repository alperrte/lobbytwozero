/**
 * Kök hata sayfasının (`app/global-error.tsx`) metinleri. O sayfa kök layout çöktüğünde açılır; next-intl sağlayıcısı da o
 * layout'ta kurulduğu için çeviri dosyası okunamaz. Metinler bu yüzden burada durur ve `messages/*.json` içindeki `Errors`
 * metinleriyle aynıdır; `global-error-messages.test.ts` ikisinin ayrışmasını yakalar.
 */
export const globalErrorMessages = {
  tr: {
    title: "Beklenmeyen bir hata oluştu",
    description: "Sayfa yüklenirken bir sorun çıktı. Yeniden deneyebilirsin.",
    retry: "Tekrar dene",
    home: "Ana sayfaya dön",
    reference: "Hata kodu"
  },
  en: {
    title: "Something went wrong",
    description: "The page hit a problem while loading. You can try again.",
    retry: "Try again",
    home: "Back to home",
    reference: "Error code"
  }
} as const;

export type GlobalErrorLocale = keyof typeof globalErrorMessages;

/** Adresin ilk parçasından dil (`/en/...` → en); tanınmazsa varsayılan Türkçe. */
export function globalErrorLocale(pathname: string | null): GlobalErrorLocale {
  return pathname?.split("/")[1] === "en" ? "en" : "tr";
}
