import "server-only";
import { getLocale } from "next-intl/server";
import { cookies } from "next/headers";
import { notFound } from "next/navigation";
import { cache } from "react";
import { redirect } from "@/i18n/navigation";
import { apiBaseUrl } from "./api-base";
import type { components } from "./api-types";

export type Me = components["schemas"]["Me"];

async function request(path: string): Promise<Response> {
  const session = (await cookies()).get("MEZUN_SESSION");
  return fetch(new URL(`/api/v1${path}`, apiBaseUrl()), {
    headers: session ? { Cookie: `MEZUN_SESSION=${session.value}` } : {},
    cache: "no-store",
    signal: AbortSignal.timeout(5000),
  });
}

/** Кто вошёл, или null для гостя и заблокированного. Сбой api выбрасывает ошибку. */
export const getMe = cache(async (): Promise<Me | null> => {
  if (!(await cookies()).has("MEZUN_SESSION")) return null;
  const response = await request("/me");
  if (response.status === 401 || response.status === 403) return null;
  if (!response.ok) throw new Error(`GET /me: ${response.status}`);
  return (await response.json()) as Me;
});

export function isAdmin(me: Me): boolean {
  return me.roles.some((grant) => grant.role !== "AMBASSADOR");
}

export function isSuperAdmin(me: Me): boolean {
  return me.roles.some((grant) => grant.role === "SUPER_ADMIN");
}

export function canSeeFund(me: Me): boolean {
  return me.roles.length > 0 || isApproved(me);
}

export function canSeeAlumni(me: Me): boolean {
  return isAdmin(me) || isApproved(me);
}

/** Новости и ивенты открыты и до подтверждения заявки, но не после отказа. */
export function canRead(me: Me): boolean {
  return me.roles.length > 0 || me.memberships.some(({ status }) => status === "approved" || status === "pending");
}

export function isApproved(me: Me): boolean {
  return me.memberships.some((membership) => membership.status === "approved");
}

/** Гостя отправляет на страницу входа. */
export async function requireMe(): Promise<Me> {
  const me = await getMe();
  if (!me) return redirect({ href: "/login", locale: await getLocale() });
  return me;
}

/** Чужой или несуществующий объект показывает страницу 404. */
export async function apiGet<T>(path: string): Promise<T> {
  const response = await request(path);
  if (response.status === 404) notFound();
  if (!response.ok) throw new Error(`GET ${path.split("?")[0]}: ${response.status}`);
  return (await response.json()) as T;
}
