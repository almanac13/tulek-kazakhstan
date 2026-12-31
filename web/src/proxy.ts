import createMiddleware from "next-intl/middleware";
import { NextRequest, NextResponse } from "next/server";
import { routing } from "./i18n/routing";
import { apiBaseUrl } from "./lib/api-base";

const localize = createMiddleware(routing);
const isDev = process.env.NODE_ENV === "development";

/** Скрипт выполнится, только если знает nonce этого ответа. Чужой скрипт из текста его не знает. */
function contentSecurityPolicy(nonce: string): string {
  return [
    "default-src 'self'",
    `script-src 'self' 'nonce-${nonce}' 'strict-dynamic'${isDev ? " 'unsafe-eval'" : ""}`,
    // В режиме разработки Next.js вставляет стили без nonce.
    `style-src 'self' ${isDev ? "'unsafe-inline'" : `'nonce-${nonce}'`}`,
    "img-src 'self' data:",
    "object-src 'none'",
    "base-uri 'none'",
    "form-action 'self'",
    "frame-ancestors 'none'",
  ].join("; ");
}

export default function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  // Браузер обращается к api через тот же адрес, что и к сайту: cookie остаются своими.
  // В production этот путь отдаёт сразу Caddy.
  if (pathname.startsWith("/api/v1/")) {
    return NextResponse.rewrite(new URL(pathname + search, apiBaseUrl()));
  }
  const policy = contentSecurityPolicy(btoa(crypto.randomUUID()));
  // Из этого заголовка запроса Next.js берёт nonce для своих скриптов.
  const headers = new Headers(request.headers);
  headers.set("Content-Security-Policy", policy);
  const response = localize(new NextRequest(request, { headers }));
  response.headers.set("Content-Security-Policy", policy);
  return response;
}

export const config = {
  matcher: ["/api/v1/:path*", "/((?!api|_next|.*\\..*).*)"],
};
