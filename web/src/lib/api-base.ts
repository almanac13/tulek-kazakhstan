export function apiBaseUrl(): string {
  return process.env.API_INTERNAL_URL ?? "http://localhost:8080";
}
