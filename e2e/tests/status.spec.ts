import { expect, test, type Page } from "@playwright/test";

const working = "http://localhost:3100";
const apiDown = "http://localhost:3101";

async function expectNoSidewaysScroll(page: Page) {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBe(0);
}

test("показывает, что api работает", async ({ page }) => {
  await page.goto(`${working}/ru/status`);
  await expect(page.getByRole("status").filter({ hasText: "Сервер API" })).toContainText("Работает");
  await expectNoSidewaysScroll(page);
});

test("показывает, что api не отвечает", async ({ page }) => {
  await page.goto(`${apiDown}/ru/status`);
  await expect(page.getByRole("status").filter({ hasText: "Сервер API" })).toContainText("Не отвечает");
  await expectNoSidewaysScroll(page);
});

test("язык переключается с клавиатуры", async ({ page }) => {
  await page.goto(`${working}/ru/status`);
  const kazakh = page.getByRole("link", { name: "Қазақша" });
  await kazakh.focus();
  await page.keyboard.press("Enter");
  await expect(page).toHaveURL(`${working}/kk`);
  await expect(page.locator("html")).toHaveAttribute("lang", "kk");
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Лицей түлектері, өз адамдарымыз");
  await expectNoSidewaysScroll(page);
});

test("неизвестный адрес отвечает переведённой 404", async ({ page }) => {
  const response = await page.goto(`${working}/ru/net-takoy-stranicy`);
  expect(response?.status()).toBe(404);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Страница не найдена");
});
