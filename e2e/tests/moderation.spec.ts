import { randomUUID } from "node:crypto";
import { expect, test, type Browser, type Page } from "@playwright/test";
import { expectNoSidewaysScroll, login, web } from "./helpers";

const local = "mezun-local-2026";

async function open(browser: Browser, page: Page, email: string): Promise<Page> {
  const context = await browser.newContext({ viewport: page.viewportSize() });
  const other = await context.newPage();
  await login(other, `${email}@mezun.example`, local);
  return other;
}

test("достижение: добавить, пожаловаться, скрыть, увидеть в журнале", async ({ page, browser }) => {
  const title = `Кубок ${randomUUID().slice(0, 8)}`;
  await login(page, "approved@mezun.example", local);
  await page.getByRole("link", { name: "Достижения", exact: true }).click();
  await page.getByRole("link", { name: "Добавить достижение" }).click();
  await page.getByLabel("Чего вы достигли").fill(title);
  await page.getByLabel("Категория").selectOption({ label: "Спорт" });
  await page.getByLabel("Год", { exact: true }).fill("2024");
  await page.getByLabel("Ссылка").fill("https://example.com/cup");
  await expectNoSidewaysScroll(page);
  await page.getByRole("button", { name: "Сохранить" }).click();
  await expect(page.getByRole("heading", { name: title })).toBeVisible();

  const classmate = await open(browser, page, "ambassador");
  await classmate.goto(`${web}/ru/achievements?category=science`);
  await expect(classmate.getByRole("heading", { level: 1, name: "Достижения" })).toBeVisible();
  await expect(classmate.getByText(title)).toHaveCount(0);
  await classmate.goto(`${web}/ru/achievements?category=sport`);
  await classmate.getByRole("button", { name: `Пожаловаться: ${title}` }).click();
  await classmate.getByLabel("Что не так").selectOption({ label: "Неправда" });
  await classmate.getByLabel("Подробности").fill(`Жалоба на ${title}`);
  await expectNoSidewaysScroll(classmate);
  await classmate.getByRole("button", { name: "Отправить жалобу" }).click();
  await expect(classmate.getByText("Жалоба отправлена")).toBeVisible();

  const admin = await open(browser, page, "school.admin");
  await admin.getByRole("link", { name: "Жалобы" }).click();
  await expect(admin.getByText(`Жалоба на ${title}`)).toBeVisible();
  await admin.getByRole("button", { name: `Скрыть: ${title}` }).click();
  await admin.getByRole("button", { name: "Да, скрыть" }).click();
  await expect(admin.getByRole("button", { name: `Скрыть: ${title}` })).toHaveCount(0);
  await expectNoSidewaysScroll(admin);
  await admin.getByRole("button", { name: `Нарушение было: ${title}` }).click();
  await expect(admin.getByText(`Жалоба на ${title}`)).toHaveCount(0);

  await classmate.reload();
  await expect(classmate.getByRole("heading", { level: 1, name: "Достижения" })).toBeVisible();
  await expect(classmate.getByText(title)).toHaveCount(0);

  const superAdmin = await open(browser, page, "super.admin");
  await superAdmin.getByRole("link", { name: "Журнал" }).click();
  await superAdmin.getByLabel("Действие").selectOption({ label: "Достижение скрыто" });
  await superAdmin.getByRole("button", { name: "Показать" }).click();
  await expect(superAdmin.getByRole("heading", { level: 2, name: "Достижение скрыто" }).first()).toBeVisible();
  await expectNoSidewaysScroll(superAdmin);
  await admin.goto(`${web}/ru/admin/journal`);
  await expect(admin.getByText("Журнал действий")).toHaveCount(0);
  for (const other of [classmate, admin, superAdmin]) await other.context().close();
});

test("фонд: отклик, список у админа, отмена", async ({ page, browser }) => {
  const title = `Проект ${randomUUID().slice(0, 8)}`;
  await login(page, "school.admin@mezun.example", local);
  await page.getByRole("link", { name: "Управление фондом" }).click();
  await page.getByRole("link", { name: "Создать проект" }).click();
  await page.getByLabel("Для кого").selectOption({ label: "Лицей «Тулпар»" });
  await page.getByLabel("Заголовок").fill(title);
  await page.getByLabel("Описание").fill("Нужны книги");
  await page.getByLabel("Цель, ₸").fill("1000000");
  await page.getByLabel("Собрано, ₸").fill("250000");
  await page.getByRole("button", { name: "Сохранить" }).click();
  await expect(page.getByText("Укажите дату отчёта для собранной суммы.")).toBeVisible();
  await page.getByLabel("Дата отчёта").fill("2026-01-31");
  await expectNoSidewaysScroll(page);
  await page.getByRole("button", { name: "Сохранить" }).click();
  await page.getByRole("link", { name: title }).click();
  await expect(page.getByText("Откликов пока нет")).toBeVisible();

  const alumnus = await open(browser, page, "approved");
  await alumnus.getByRole("link", { name: "Фонд", exact: true }).click();
  await expect(alumnus.getByText("не является платежом")).toBeVisible();
  await alumnus.getByRole("link", { name: title }).click();
  await expect(alumnus.getByRole("heading", { level: 1, name: title })).toBeVisible();
  await expect(alumnus.getByText("не является платежом")).toBeVisible();
  await expect(alumnus.getByText("По отчёту на 31 января 2026")).toBeVisible();
  await alumnus.getByLabel("Чем можете помочь").fill("Привезу книги");
  await expectNoSidewaysScroll(alumnus);
  await alumnus.getByRole("button", { name: "Хочу помочь" }).click();
  await expect(alumnus.getByText("Хотят помочь: 1")).toBeVisible();

  await page.reload();
  await expect(page.getByText("Привезу книги")).toBeVisible();
  await alumnus.getByRole("button", { name: "Отменить отклик" }).click();
  await expect(alumnus.getByText("Хотят помочь: 0")).toBeVisible();
  await page.reload();
  await expect(page.getByText("Откликов пока нет")).toBeVisible();

  const pending = await open(browser, page, "pending");
  await pending.goto(`${web}/ru/fund`);
  await expect(pending.getByText("Проекты фонда откроются")).toBeVisible();
  for (const other of [alumnus, pending]) await other.context().close();
});
