import { expect, type Page } from "@playwright/test";

export const web = "http://localhost:3100";
const mailpit = "http://localhost:8025";

/** Ссылка из письма. Mailpit ищет по адресу получателя. */
export async function linkFromMail(page: Page, email: string): Promise<string> {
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

export async function login(page: Page, email: string, secret: string) {
  await page.goto(`${web}/ru/login`);
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Пароль").fill(secret);
  await page.getByRole("button", { name: "Войти" }).click();
  await expect(page.getByRole("button", { name: "Выйти" })).toBeVisible();
}

export async function expectNoSidewaysScroll(page: Page) {
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
  );
  expect(overflow).toBe(0);
}
