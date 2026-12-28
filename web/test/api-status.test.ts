import assert from "node:assert/strict";
import { createServer } from "node:http";
import type { AddressInfo } from "node:net";
import { test } from "node:test";
import { fetchApiStatus } from "../src/lib/api-status.ts";

async function statusFor(code: number, body: string) {
  const server = createServer((_, response) => {
    response.writeHead(code, { "Content-Type": "application/json" }).end(body);
  });
  await new Promise<void>((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address() as AddressInfo;
  try {
    return await fetchApiStatus(`http://127.0.0.1:${port}`);
  } finally {
    server.closeAllConnections();
    server.close();
  }
}

test("UP означает, что api работает", async () => {
  assert.equal(await statusFor(200, '{"status":"UP"}'), "up");
});

test("503, чужой ответ и не JSON означают сбой", async () => {
  assert.equal(await statusFor(503, '{"status":"DOWN"}'), "down");
  assert.equal(await statusFor(200, "{}"), "down");
  assert.equal(await statusFor(200, "<html>"), "down");
});

test("недоступный адрес означает сбой", async () => {
  assert.equal(await fetchApiStatus("http://127.0.0.1:1"), "down");
});
