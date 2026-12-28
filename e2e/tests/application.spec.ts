import { randomUUID } from "node:crypto";
import { expect, test, type Browser, type Page } from "@playwright/test";

const web = "http://localhost:3100";
const mailpit = "http://localhost:8025";
const password = "correct-horse-1";

/** Ссылка из письма. Mailpit ищет по адресу получателя. */
async function linkFromMail(page: Page, email: string): Promise<string> {
  let text = "";
  await expect(async () => {
    const search = await page.request.get(`${mailpit}/api/v1/search`, {
      params: { query: `to:${email}` },
    });
    const { messages } = (await search.json()) as { messages: { ID: string }[] };
    expect(messages).toHaveLength(1);
    const message = await page.request.get(`${mailpit}/api/v1/message/${messages[0]?.ID}`);
    text = ((await message.json()) as { Text: string }).Text;
  }).toPass({ timeout: 10_000 });
  const path = /https?:\/\/[^/\s]+(\/\S+#token=\S+)/.exec(text)?.[1];
  if (!path) throw new Error("В письме нет ссылки");
  return web + path;
}

async function login(page: Page, email: string, secret: string) {
  await page.goto(`${web}/ru/login`);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Пароль").fill(secret);
  await page.getByRole("button", { name: "Войти" }).click();
  await expect(page.getByRole("button", { name: "Выйти" })).toBeVisible();
}

async function register(page: Page, name: string): Promise<string> {
  const email = `e2e-${randomUUID()}@mezun.example`;
  await page.goto(`${web}/ru`);
  await page.getByRole("link", { name: "У меня есть код" }).click();
  await page.getByLabel("Код лицея").fill("local tlp");
  await page.getByRole("button", { name: "Продолжить" }).click();
  await expect(page.getByText("Лицей «Тулпар»")).toBeVisible();
  await page.getByLabel("Год выпуска").selectOption("2024");
  await page.getByLabel("Имя и фамилия").fill(name);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Пароль").fill(password);
  await page.getByLabel("Мне уже исполнилось 18 лет").check();
  await page.getByLabel("Я согласен на обработку персональных данных").check();
  await page.getByRole("button", { name: "Отправить заявку" }).click();
  await expect(page.getByRole("heading", { name: "Проверьте почту" })).toBeVisible();

  await page.goto(await linkFromMail(page, email));
  await page.getByRole("button", { name: "Подтвердить" }).click();
  await expect(page.getByRole("heading", { name: "Email подтверждён" })).toBeVisible();
  return email;
}

/** Отдельный браузер представителя выпуска, того же размера. */
async function asAmbassador(browser: Browser, page: Page, action: (page: Page) => Promise<void>) {
  const context = await browser.newContext({ viewport: page.viewportSize() });
  const ambassador = await context.newPage();
  await login(ambassador, "ambassador@mezun.example", "mezun-local-2026");
  await expect(ambassador.getByRole("heading", { name: "Заявки на проверку" })).toBeVisible();
  await action(ambassador);
  await context.close();
}

async function expectNoSidewaysScroll(page: Page) {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBe(0);
}

test("от кода лицея до подтверждённого доступа", async ({ page, browser }) => {
  const name = `Проверкин ${randomUUID().slice(0, 8)}`;
  const email = await register(page, name);
  await login(page, email, password);
  await expect(page.getByText("На проверке")).toBeVisible();
  await expectNoSidewaysScroll(page);

  // Очередь заявок для pending не существует.
  await page.goto(`${web}/ru/admin/applications`);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Страница не найдена");

  await asAmbassador(browser, page, async (ambassador) => {
    await expectNoSidewaysScroll(ambassador);
    await ambassador.getByRole("button", { name: `Подтвердить: ${name}` }).click();
    await expect(ambassador.getByText(`${name}: доступ открыт, TLP-2024-`)).toBeVisible();
    await expect(ambassador.getByRole("heading", { name })).toHaveCount(0);
  });

  await page.goto(`${web}/ru/application`);
  await expect(page.getByText("Доступ открыт")).toBeVisible();
  await expect(page.getByText(/^TLP-2024-\d{4}$/)).toBeVisible();

  await page.getByRole("button", { name: "Выйти" }).click();
  await expect(page.getByRole("heading", { name: "Вход" })).toBeVisible();
  await page.goto(`${web}/ru/application`);
  await expect(page.getByRole("heading", { name: "Вход" })).toBeVisible();
});

test("отказ с причиной и повторная заявка", async ({ page, browser }) => {
  const name = `Повторов ${randomUUID().slice(0, 8)}`;
  const email = await register(page, name);
  await asAmbassador(browser, page, async (ambassador) => {
    await ambassador.getByRole("button", { name: `Отклонить: ${name}` }).click();
    await ambassador.getByLabel("Причина отказа").fill("Укажите верный год");
    await ambassador.getByRole("button", { name: "Отклонить с этой причиной" }).click();
    await expect(ambassador.getByText(`${name}: заявка отклонена`)).toBeVisible();
  });

  await login(page, email, password);
  await expect(page.getByText("Причина: Укажите верный год")).toBeVisible();
  await page.getByLabel("Код лицея").fill("LOCAL-TLP");
  await page.getByRole("button", { name: "Продолжить" }).click();
  await page.getByLabel("Год выпуска").selectOption("2023");
  await page.getByRole("button", { name: "Подать снова" }).click();
  await expect(page.getByText("На проверке")).toBeVisible();
  await expect(page.getByText("выпуск 2023")).toBeVisible();
});

test("неверный пароль показывает понятную ошибку", async ({ page }) => {
  await page.goto(`${web}/ru/login`);
  await page.getByLabel("Email").fill(`nobody-${randomUUID()}@mezun.example`);
  await page.getByLabel("Пароль").fill("wrong-password");
  await page.getByRole("button", { name: "Войти" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "Неверный email или пароль" })).toBeVisible();
});
