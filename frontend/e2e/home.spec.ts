import { test, expect, type Page } from "@playwright/test";

/** React bağlanana kadar bekler (etkileşim hydration öncesi kaybolmasın). */
async function waitForHydration(page: Page) {
  await page.waitForFunction(() =>
    Object.keys(document.querySelector("button") ?? {}).some((key) =>
      key.startsWith("__reactProps")
    )
  );
}

test("Ana sayfa acilir ve varsayilan dil Turkcedir", async ({
  page
}) => {
  await page.goto("/");

  await expect(page).toHaveTitle("LTZ | Anasayfa");
  await expect(page.locator("html")).toHaveAttribute("lang", "tr");
  await expect(
    page.getByRole("heading", { level: 1, name: "Kütüphaneni topla, ekibini bul." })
  ).toBeVisible();
});

test("Dil Ingilizceye degistirilebilir ve ayni rotada kalir", async ({
  page
}) => {
  await page.goto("/");
  await waitForHydration(page);

  await page.getByRole("button", { name: "Dil: Türkçe" }).click();
  await page.getByRole("menuitemradio", { name: "English" }).click();

  await expect(page.locator("html")).toHaveAttribute("lang", "en");
  await expect(
    page.getByRole("heading", { level: 1, name: "Gather your library, find your squad." })
  ).toBeVisible();
  await expect(page).toHaveURL(/\/en\/?$/);
});
