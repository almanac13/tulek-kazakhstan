import { ApiError } from "./api-client";

/** Секрет из письма стоит после # и не уходит на сервер вместе с адресом страницы. */
export function linkToken(): string {
  const token = new URLSearchParams(window.location.hash.slice(1)).get("token");
  if (!token) throw new ApiError("link_invalid");
  return token;
}
