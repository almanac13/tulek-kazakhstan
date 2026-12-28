import createMiddleware from "next-intl/middleware";
import { NextResponse, type NextRequest } from "next/server";
import { routing } from "./i18n/routing";
import { apiBaseUrl } from "./lib/api-base";

const localize = createMiddleware(routing);

export default function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  // Браузер обращается к api через тот же адрес, что и к сайту: cookie остаются своими.
  // В production этот путь отдаёт сразу Caddy.
  if (pathname.startsWith("/api/v1/")) {
    return NextResponse.rewrite(new URL(pathname + search, apiBaseUrl()));
  }
  return localize(request);
}

export const config = {
  matcher: ["/api/v1/:path*", "/((?!api|_next|.*\\..*).*)"],
};
