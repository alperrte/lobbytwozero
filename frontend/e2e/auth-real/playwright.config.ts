import { defineConfig, devices } from "@playwright/test";

// Gerçek yığın (ltz-dev + Mailpit) ve 5001'de çalışan ön yüz gerekir. Sahte yanıt yoktur.
export default defineConfig({
  testDir: ".",
  testMatch: "*.e2e.ts",
  workers: 1,
  retries: 0,
  timeout: 90_000,
  expect: { timeout: 15_000 },
  reporter: [["line"]],
  outputDir: "../../test-results/auth-real",
  use: { baseURL: "http://localhost:5001", locale: "tr-TR", screenshot: "only-on-failure", trace: "retain-on-failure" },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }]
});
