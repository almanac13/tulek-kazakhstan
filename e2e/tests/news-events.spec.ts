import { randomUUID } from "node:crypto";
import { expect, test, type Browser, type Page } from "@playwright/test";
import { expectNoSidewaysScroll, login, web } from "./helpers";

const local = "mezun-local-2026";

/** Отдельный браузер того же размера. */
async function open(browser: Browser, page: Page, email: string): Promise<Page> {
  const context = await browser.newContext({ viewport: page.viewportSize() });
  const other = await context.newPage();
  await login(other, `${email}@mezun.example`, local);
  return other;
}

/** Ждёт саму страницу: в списке есть такой же текст. */
async function openItem(page: Page, title: string, heading = title) {
  await page.getByRole("link", { name: title }).click();
  await expect(page.getByRole("heading", { level: 1, name: heading })).toBeVisible();
}

test("черновик не виден до публикации", async ({ page, browser }) => {
  const title = `Новость ${randomUUID().slice(0, 8)}`;
  await login(page, "school.admin@mezun.example", local);
  await page.getByRole("link", { name: "Управление новостями" }).click();
  await page.getByRole("link", { name: "Написать новость" }).click();
  await page.getByLabel("Для кого").selectOption({ label: "Лицей «Тулпар»" });
  await page.getByLabel("Заголовок").fill(title);
  await page.getByLabel("Текст").fill("<b>Не жирный</b>\nВторая строка");
  await expectNoSidewaysScroll(page);
  await page.getByRole("button", { name: "Сохранить" }).click();
  await expect(page.getByRole("link", { name: title })).toBeVisible();

  const reader = await open(browser, page, "pending");
  await reader.goto(`${web}/ru/news`);
  await expect(reader.getByRole("link", { name: "В «Тулпаре» новый кабинет физики" })).toBeVisible();
  await expect(reader.getByText("«Самрук» собирает фотоархив")).toHaveCount(0);
  await expect(reader.getByText(title)).toHaveCount(0);

  await openItem(page, title, "Правка новости");
  await page.getByLabel("Опубликовать").check();
  await page.getByRole("button", { name: "Сохранить" }).click();
  await expect(page.getByText("Сохранено")).toBeVisible();

  await reader.reload();
  await openItem(reader, title);
  await expect(reader.getByText("<b>Не жирный</b>")).toBeVisible();
  await expectNoSidewaysScroll(reader);
  await reader.context().close();
});

test("ивент с одним местом: занять, освободить, отменить", async ({ page, browser }) => {
  const title = `Встреча ${randomUUID().slice(0, 8)}`;
  // Браузер в другом часовом поясе не сдвигает время ивента.
  const context = await browser.newContext({
    viewport: page.viewportSize(),
    timezoneId: "America/New_York",
  });
  const host = await context.newPage();
  await login(host, "ambassador@mezun.example", local);
  await host.getByRole("link", { name: "Управление ивентами" }).click();
  await host.getByRole("link", { name: "Создать ивент" }).click();
  await host.getByLabel("Заголовок").fill(title);
  await host.getByLabel("Дата и время").fill("2090-01-10T18:30");
  await host.getByLabel("Место", { exact: true }).fill("Кафе");
  await host.getByLabel("Сколько мест").fill("1");
  await host.getByLabel("Описание").fill("Собираемся");
  await expectNoSidewaysScroll(host);
  await host.getByRole("button", { name: "Сохранить" }).click();
  await openItem(host, title);
  await expect(host.getByText("10 января 2090", { exact: false })).toContainText("18:30");
  await expect(host.getByLabel("Дата и время")).toHaveValue("2090-01-10T18:30");

  const pending = await open(browser, page, "pending");
  await pending.goto(`${web}/ru/events`);
  await openItem(pending, title);
  await expect(pending.getByText("Отметиться можно будет")).toBeVisible();
  await expect(pending.getByRole("button", { name: "Пойду" })).toHaveCount(0);
  await pending.context().close();

  await login(page, "approved@mezun.example", local);
  await page.getByRole("link", { name: "Ивенты" }).click();
  await expectNoSidewaysScroll(page);
  await openItem(page, title);
  const eventUrl = page.url();
  await page.getByRole("button", { name: "Пойду", exact: true }).click();
  await expect(page.getByText("Вы идёте")).toBeVisible();
  await expect(page.getByText("свободно мест: 0")).toBeVisible();

  await host.goto(eventUrl);
  await expect(host.getByText("Мест больше нет")).toBeVisible();
  await expect(host.getByRole("button", { name: "Пойду" })).toHaveCount(0);

  await page.goto(`${web}/ru/events`);
  await page.getByLabel("Только куда я иду").check();
  await page.getByRole("button", { name: "Показать" }).click();
  await expect(page).toHaveURL(/mine=true/);
  await openItem(page, title);
  await page.getByRole("button", { name: "Не пойду" }).click();
  await expect(page.getByText("свободно мест: 1")).toBeVisible();

  await host.goto(eventUrl.replace("/events/", "/admin/events/"));
  await host.getByRole("button", { name: `Отменить ивент: ${title}` }).click();
  await host.getByRole("button", { name: "Да, отменить ивент" }).click();
  await expect(host.getByText("Ивент отменён")).toBeVisible();
  await context.close();
  await page.reload();
  await expect(page.getByText("Ивент отменён")).toBeVisible();
  await expect(page.getByRole("button", { name: "Пойду" })).toHaveCount(0);
});
