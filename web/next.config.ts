import type { NextConfig } from "next";
import createNextIntlPlugin from "next-intl/plugin";

const nextConfig: NextConfig = {
  poweredByHeader: false,
  // Правила для агентов лежат в CLAUDE.md, AGENTS.md не нужен.
  agentRules: false,
  experimental: { agentUpgrade: false },
};

export default createNextIntlPlugin("./src/i18n/request.ts")(nextConfig);
