import { defineConfig, devices } from "@playwright/test";

/**
 * Canlı kabul: çalışan geliştirme yığınına (frontend + gateway + gerçek servisler) karşı koşar.
 * Sunucu başlatmaz ve sahte yanıt kullanmaz. Kimlik bilgileri yalnız ortam değişkenlerinden okunur.
 */
const baseURL = process.env.LTZ_LIVE_BASE_URL ?? "http://localhost:5001";

export default defineConfig({
  testDir: "..",
  testMatch: "hardware-moderation-real.spec.ts",
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 180000,
  reporter: "list",
  outputDir: "../../test-results/hardware-moderation-live",
  use: { baseURL, locale: "tr-TR", trace: "retain-on-failure", screenshot: "only-on-failure" },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }]
});
