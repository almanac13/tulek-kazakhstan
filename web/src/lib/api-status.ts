import { apiBaseUrl } from "./api-base.ts";

export type ApiStatus = "up" | "down";

/** Вызывается на сервере. Любой сбой, включая таймаут, означает «не отвечает». */
export async function fetchApiStatus(
  baseUrl = apiBaseUrl(),
): Promise<ApiStatus> {
  try {
    const response = await fetch(new URL("/actuator/health", baseUrl), {
      cache: "no-store",
      signal: AbortSignal.timeout(3000),
    });
    if (!response.ok) return "down";
    const body: unknown = await response.json();
    return typeof body === "object" && body !== null && "status" in body && body.status === "UP"
      ? "up"
      : "down";
  } catch {
    return "down";
  }
}
