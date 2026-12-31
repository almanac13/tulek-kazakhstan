import type { NextConfig } from "next";
import createNextIntlPlugin from "next-intl/plugin";

const nextConfig: NextConfig = {
  poweredByHeader: false,
  // Образ Docker собирается без лишних пакетов, см. web/Dockerfile.
  output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
  // Content-Security-Policy меняется с каждым ответом, её ставит proxy.ts.
  headers: async () => [
    {
      source: "/:path*",
      headers: [
        { key: "X-Content-Type-Options", value: "nosniff" },
        { key: "X-Frame-Options", value: "DENY" },
        { key: "Referrer-Policy", value: "same-origin" },
        { key: "Permissions-Policy", value: "camera=(), geolocation=(), microphone=()" },
      ],
    },
  ],
  // Правила для агентов лежат в CLAUDE.md, AGENTS.md не нужен.
  agentRules: false,
  experimental: { agentUpgrade: false },
};

export default createNextIntlPlugin("./src/i18n/request.ts")(nextConfig);
