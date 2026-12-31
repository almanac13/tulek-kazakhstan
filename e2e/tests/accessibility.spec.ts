import AxeBuilder from "@axe-core/playwright";
import { expect, test, type Page } from "@playwright/test";
import { expectNoSidewaysScroll, login, web } from "./helpers";

const password = "mezun-local-2026";
const seed = (kind: string, n: number) => `00000000-0000-7000-${kind}-${String(n).padStart(12, "0")}`;

const pages: Record<string, string[]> = {
  guest: [
    "",
    "/login",
    "/register",
    "/forgot-password",
    "/reset-password",
    "/verify-email",
    "/accept-invitation",
    "/account-deleted",
    "/status",
    "/net-takoy-stranicy",
  ],
  "approved@mezun.example": [
    "",
    "/news",
    `/news/${seed("8500", 1)}`,
    "/events",
    `/events/${seed("8600", 2)}`,
    "/alumni",
    `/alumni/${seed("8300", 3)}`,
    "/achievements",
    "/achievements/new",
    "/fund",
    `/fund/${seed("8800", 1)}`,
    "/application",
    "/profile",
  ],
  "pending@mezun.example": ["", "/application", "/alumni", "/fund"],
  "rejected@mezun.example": ["/application", "/news"],
  "super.admin@mezun.example": [
    "/admin/applications",
    "/admin/news",
    "/admin/news/new",
    `/admin/news/${seed("8500", 3)}`,
    "/admin/events",
    "/admin/events/new",
    `/admin/events/${seed("8600", 3)}`,
    "/admin/fund",
    "/admin/fund/new",
    `/admin/fund/${seed("8800", 1)}`,
    "/admin/reports",
    "/admin/blocked",
    "/admin/access-codes",
    "/admin/roles",
    "/admin/journal",
  ],
};

/** Ошибки в консоли, в том числе всё, что остановила Content-Security-Policy. */
function consoleErrors(page: Page): string[] {
  const errors: string[] = [];
  page.on("console", (message) => {
    if (message.type() === "error") errors.push(`${page.url()}: ${message.text()}`);
  });
  page.on("pageerror", (error) => errors.push(`${page.url()}: ${error.message}`));
  return errors;
}

for (const [who, paths] of Object.entries(pages)) {
  test(`axe, заголовки и ширина: ${who}`, async ({ page }) => {
    test.setTimeout(120_000);
    if (who !== "guest") await login(page, who, password);
    const errors = consoleErrors(page);
    for (const locale of ["ru", "kk"]) {
      for (const path of paths) {
        const url = `/${locale}${path}`;
        await test.step(url, async () => {
          const response = await page.goto(web + url);
          const heading = page.getByRole("heading", { level: 1 });
          await expect(heading, url).toHaveCount(1);
          await expect.soft(page, url).toHaveTitle(`${await heading.innerText()} · Mezun Kazakhstan`);
          expect.soft(response?.headers()["content-security-policy"], url).toContain("'nonce-");
          await expectNoSidewaysScroll(page);
          const { violations } = await new AxeBuilder({ page })
            .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa", "best-practice"])
            .analyze();
          expect
            .soft(
              violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(" ")).join("; ")}`),
              url,
            )
            .toEqual([]);
        });
      }
    }
    // Страница 404 сама по себе пишет в консоль ошибку загрузки.
    expect(errors.filter((text) => !text.includes("status of 404"))).toEqual([]);
  });
}

test("с клавиатуры: пропустить меню, войти, отметиться на ивенте", async ({ page }, { project }) => {
  // Размеры экрана проверяются одновременно, поэтому у каждого свой человек.
  const email = project.name === "desktop" ? "approved@mezun.example" : "ambassador@mezun.example";
  await page.goto(`${web}/ru/login`);
  await page.keyboard.press("Tab");
  const skip = page.getByRole("link", { name: "Перейти к содержимому" });
  await expect(skip).toBeFocused();
  await expect(skip).toBeInViewport();
  await page.keyboard.press("Enter");
  await page.keyboard.press("Tab");
  await expect(page.getByLabel("Email")).toBeFocused();
  await page.keyboard.type(email);
  await page.keyboard.press("Tab");
  await expect(page.getByLabel("Пароль")).toBeFocused();
  await page.keyboard.type(password);
  await page.keyboard.press("Enter");
  await expect(page.getByRole("button", { name: "Выйти" })).toBeVisible();

  await page.goto(`${web}/ru/events/${seed("8600", 3)}`);
  await page.keyboard.press("Tab");
  await page.keyboard.press("Enter");
  const going = page.getByRole("button", { name: "Пойду", exact: true });
  for (let i = 0; i < 5 && !(await going.evaluate((e) => e === document.activeElement)); i++) {
    await page.keyboard.press("Tab");
  }
  await expect(going).toBeFocused();
  await page.keyboard.press("Enter");
  const notGoing = page.getByRole("button", { name: "Не пойду", exact: true });
  await expect(notGoing).toBeVisible();
  // Кнопка сменилась, но место на странице не потеряно.
  await expect(notGoing).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(going).toBeVisible();
});

const openers: [who: string, path: string, name: RegExp][] = [
  ["approved", `/ru/alumni/${seed("8300", 3)}`, /^Пожаловаться: /],
  ["approved", "/ru/profile", /^Удалить аккаунт/],
  ["super.admin", `/ru/alumni/${seed("8300", 4)}`, /^Заблокировать: /],
  ["super.admin", "/ru/admin/applications", /^Отклонить: Тимур/],
  ["super.admin", "/ru/admin/access-codes", /^Выдать новый код: /],
];

for (const [who, path, name] of openers) {
  test(`с клавиатуры: отмена возвращает фокус на кнопку ${name.source}`, async ({ page }) => {
    await login(page, `${who}@mezun.example`, password);
    await page.goto(web + path);
    const opener = page.getByRole("button", { name }).first();
    await opener.focus();
    await page.keyboard.press("Enter");
    // Фокус уже внутри открывшейся формы.
    const cancel = page.getByRole("button", { name: "Отмена" });
    await expect(cancel).toBeVisible();
    await expect(page.locator("main :focus")).toHaveCount(1);
    await cancel.focus();
    await page.keyboard.press("Enter");
    await expect(opener).toBeFocused();
  });
}
