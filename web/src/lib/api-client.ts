import type { components } from "./api-types";

export type Schemas = components["schemas"];

/** Ошибка api. По code выбирается текст из messages/errors. */
export class ApiError extends Error {
  readonly code: string;

  constructor(code: string) {
    super(code);
    this.code = code;
  }
}

function csrfToken(): string | undefined {
  return document.cookie
    .split("; ")
    .find((cookie) => cookie.startsWith("XSRF-TOKEN="))
    ?.slice("XSRF-TOKEN=".length);
}

async function errorCode(response: Response): Promise<string> {
  const problem: unknown = await response.json().catch(() => null);
  if (problem && typeof problem === "object" && "code" in problem) return String(problem.code);
  if (response.status === 400) return "invalid";
  if (response.status === 401) return "unauthorized";
  return "generic";
}

export async function post<Result = void>(path: string, body?: object): Promise<Result> {
  if (!csrfToken()) await fetch("/api/v1/auth/csrf");
  const response = await fetch(`/api/v1${path}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": csrfToken() ?? "" },
    body: body ? JSON.stringify(body) : undefined,
  });
  if (!response.ok) throw new ApiError(await errorCode(response));
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as Result;
}
