import { expect, test } from "@playwright/test";
import { login, web } from "./helpers";

const password = "mezun-local-2026";

test("разметка в новости показывается текстом и не выполняется", async ({ page }) => {
  await login(page, "school.admin@mezun.example", password);
  const title = `<img src=x onerror="document.title='взлом'"> ${Date.now()}`;
  const body = "<script>document.title='взлом'</script> [ссылка](javascript:alert(1))";
  await page.goto(`${web}/ru/admin/news/new`);
  await page.getByLabel("Заголовок").fill(title);
  await page.getByLabel("Текст").fill(body);
  await page.getByLabel("Опубликовать").check();
  await page.getByRole("button", { name: "Сохранить" }).click();
  await expect(page).not.toHaveURL(/\/new$/);

  await page.goto(`${web}/ru/news`);
  await page.getByRole("link", { name: title }).click();
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(title);
  await expect(page.getByText(body)).toBeVisible();
  await expect(page.locator("main img, main script, main a[href^='javascript']")).toHaveCount(0);
  await expect(page).not.toHaveTitle("взлом");
});

/** Вторая линия: даже если разметка когда-нибудь попадёт на страницу, скрипт не сработает. */
test("Content-Security-Policy останавливает чужой скрипт", async ({ page }) => {
  await page.goto(`${web}/ru/login`);
  const ran = await page.evaluate(async () => {
    const holder = document.createElement("div");
    holder.innerHTML = `<img src="data:," onerror="window.hacked = true">`;
    const script = document.createElement("script");
    script.textContent = "window.hacked = true";
    document.body.append(holder);
    document.body.insertAdjacentHTML("beforeend", script.outerHTML);
    await new Promise((resolve) => setTimeout(resolve, 300));
    return "hacked" in window;
  });
  expect(ran).toBe(false);
});

test("страница не загружает заранее остальные", async ({ page }) => {
  await login(page, "super.admin@mezun.example", password);
  const extra: string[] = [];
  page.on("request", (request) => {
    if (request.url().includes("_rsc=")) extra.push(request.url());
  });
  await page.goto(`${web}/ru/news`);
  await page.waitForLoadState("networkidle");
  expect(extra).toEqual([]);
});
