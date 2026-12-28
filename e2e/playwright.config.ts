import { defineConfig, devices } from "@playwright/test";

/** Нужны запущенный api на 8080 и собранный web (npm run build). */
const web = (port: number, apiUrl: string) => ({
  command: `npm run start -- -p ${port}`,
  cwd: "../web",
  env: { API_INTERNAL_URL: apiUrl },
  url: `http://localhost:${port}/ru/status`,
  reuseExistingServer: false,
});

export default defineConfig({
  testDir: "./tests",
  forbidOnly: Boolean(process.env.CI),
  reporter: process.env.CI ? [["list"], ["html", { open: "never" }]] : "list",
  use: { trace: "retain-on-failure" },
  projects: [
    { name: "desktop", use: { ...devices["Desktop Chrome"] } },
    {
      name: "phone-360",
      use: { ...devices["Desktop Chrome"], viewport: { width: 360, height: 740 } },
    },
  ],
  // Второй экземпляр смотрит на закрытый порт и показывает сбой.
  webServer: [web(3100, "http://localhost:8080"), web(3101, "http://127.0.0.1:1")],
});
