import { randomUUID } from "node:crypto";
import { readFile } from "node:fs/promises";
import { expect, test } from "@playwright/test";
import { expectNoSidewaysScroll, linkFromMail, login, web } from "./helpers";

const local = "mezun-local-2026";
const password = "correct-horse-1";

test("скрытый город не виден и не находится", async ({ page }) => {
  await login(page, "ambassador@mezun.example", local);
  await page.getByRole("link", { name: "Выпускники" }).click();
  await expect(page.getByRole("link", { name: "Айгуль Образцова" })).toBeVisible();
  await expectNoSidewaysScroll(page);

  await page.getByLabel("Город", { exact: true }).fill("вымышленск");
  await page.getByRole("button", { name: "Найти" }).click();
  await expect(page.getByText("Найдено: 1")).toBeVisible();
  await expect(page.getByRole("link", { name: "Дана Примерова" })).toBeVisible();

  await page.getByLabel("Город", { exact: true }).fill("Тайноград");
  await page.getByRole("button", { name: "Найти" }).click();
  await expect(page.getByText("Никого не нашли")).toBeVisible();

  await page.getByRole("link", { name: "Сбросить" }).click();
  await page.getByRole("link", { name: "Айгуль Образцова" }).click();
  await expect(page.getByText("TLP-2024-0004")).toBeVisible();
  await expect(page.getByText("Врач")).toBeVisible();
  await expect(page.getByText("Тайноград")).toHaveCount(0);
  await expect(page.getByText("Телефон")).toHaveCount(0);
  await expectNoSidewaysScroll(page);
});

test("список закрыт до подтверждения заявки", async ({ page }) => {
  await login(page, "pending@mezun.example", local);
  await page.goto(`${web}/ru/alumni`);
  await expect(page.getByText("Список откроется, когда вашу заявку подтвердят.")).toBeVisible();
});

test("роль по приглашению, профиль, фото, выгрузка и удаление", async ({ page, browser }) => {
  const email = `e2e-${randomUUID()}@mezun.example`;
  const name = `Сотрудник ${randomUUID().slice(0, 8)}`;
  const context = await browser.newContext({ viewport: page.viewportSize() });
  const admin = await context.newPage();
  await login(admin, "super.admin@mezun.example", local);
  await admin.getByRole("link", { name: "Роли" }).click();
  await admin.getByLabel("Роль", { exact: true }).selectOption({ label: "Админ лицея" });
  await admin.getByLabel("Лицей", { exact: true }).selectOption({ label: "Лицей «Самрук»" });
  await admin.getByLabel("Email").fill(email);
  await admin.getByRole("button", { name: "Назначить" }).click();
  await expect(admin.getByText(`${email}: приглашение отправлено`)).toBeVisible();
  await expectNoSidewaysScroll(admin);

  await page.goto(await linkFromMail(page, email));
  await page.getByLabel("Имя и фамилия").fill(name);
  await page.getByLabel("Пароль").fill(password);
  await page.getByLabel("Мне уже исполнилось 18 лет").check();
  await page.getByLabel("Я согласен на обработку персональных данных").check();
  await page.getByRole("button", { name: "Создать аккаунт" }).click();
  await expect(page.getByRole("heading", { name: "Аккаунт создан" })).toBeVisible();

  await login(page, email, password);
  await page.getByRole("link", { name: "Профиль" }).click();
  await page.getByLabel("Город", { exact: true }).fill("Примерск");
  await page.getByLabel("Телефон", { exact: true }).fill("+7 (700) 000-00-09");
  await page.getByLabel("Навыки").fill("Физика, Java");
  await page.getByLabel("Показывать телефон").check();
  await page.getByRole("button", { name: "Сохранить" }).click();
  await expect(page.getByText("Сохранено")).toBeVisible();

  const file = page.getByLabel("Выберите файл");
  await file.setInputFiles({
    name: "fake.jpg",
    mimeType: "image/jpeg",
    buffer: Buffer.from("<script>alert(1)</script>"),
  });
  await expect(page.getByText("Не получилось прочитать фото.")).toBeVisible();
  await file.setInputFiles("fixtures/photo.jpg");
  await expect(page.getByRole("button", { name: "Удалить фото" })).toBeVisible();
  await expect
    .poll(() => page.locator("main img").evaluate((img: HTMLImageElement) => img.naturalHeight))
    .toBe(80);
  await expectNoSidewaysScroll(page);

  await page.reload();
  await expect(page.getByLabel("Навыки")).toHaveValue("Физика, Java");
  await expect(page.getByLabel("Показывать телефон")).toBeChecked();
  await expect(page.getByLabel("Показывать город")).not.toBeChecked();

  const download = page.waitForEvent("download");
  await page.getByRole("link", { name: "Скачать мои данные" }).click();
  expect(await readFile(await (await download).path(), "utf8")).toContain(email);

  // Снятая роль завершает сессию.
  await admin.reload();
  await admin.getByRole("button", { name: `Снять роль: ${name}` }).click();
  await admin.getByRole("button", { name: "Да, снять роль" }).click();
  await expect(admin.getByRole("heading", { name })).toHaveCount(0);
  await context.close();
  await page.reload();
  await expect(page.getByRole("heading", { name: "Вход" })).toBeVisible();

  await login(page, email, password);
  await page.getByRole("link", { name: "Профиль" }).click();
  await page.getByRole("button", { name: "Удалить аккаунт" }).click();
  await page.getByLabel("Введите пароль").fill("wrong-password");
  await page.getByRole("button", { name: "Удалить навсегда" }).click();
  await expect(page.getByText("Неверный пароль.")).toBeVisible();
  await page.getByLabel("Введите пароль").fill(password);
  await page.getByRole("button", { name: "Удалить навсегда" }).click();
  await expect(page.getByRole("heading", { name: "Аккаунт удалён" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Войти" })).toBeVisible();

  await page.goto(`${web}/ru/login`);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Пароль").fill(password);
  await page.getByRole("button", { name: "Войти" }).click();
  await expect(page.getByText("Неверный email или пароль")).toBeVisible();
});
